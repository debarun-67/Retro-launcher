package com.retro.launcher.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class HomeStyleSpec(
    val id: String,
    val label: String,
    val note: String,
)

/**
 * Built-in retro monochrome vector/pixel-art backdrops for the Home screen.
 * Automatically adopts the active Theme palette colors and caches rendered full-screen bitmaps
 * so Home draws at < 0.1 ms with zero runtime allocations.
 */
object HomeStyles {

    val ALL: List<HomeStyleSpec> = listOf(
        HomeStyleSpec("plain", "Plain", "Clean solid background"),
        HomeStyleSpec("grid", "Grid", "A striped sun over a floor of lines"),
        HomeStyleSpec("skyline", "Skyline", "A city at night"),
        HomeStyleSpec("hills", "Hills", "Rolling hills, low sun"),
        HomeStyleSpec("moon", "Moon", "A full moon over a calm sea"),
        HomeStyleSpec("rays", "Rays", "A rising sun"),
        HomeStyleSpec("cassette", "Cassette", "A tape cassette"),
        HomeStyleSpec("floppy", "Floppy", "A floppy disk"),
        HomeStyleSpec("equaliser", "Equaliser", "A hi-fi level display"),
        HomeStyleSpec("telly", "Telly", "A television test pattern"),
        HomeStyleSpec("cubes", "Cubes", "Stacked cubes"),
        HomeStyleSpec("globe", "Globe", "A wire globe"),
        HomeStyleSpec("radar", "Radar", "Sonar sweep & range rings"),
        HomeStyleSpec("circuit", "Circuit", "PCB traces & microchip"),
        HomeStyleSpec("vinyl", "Turntable", "Vinyl disc & tonearm"),
        HomeStyleSpec("waves", "Oscilloscope", "Layered synth waveforms"),
        HomeStyleSpec("stars", "Starfield", "Cosmic star map & ringed planet"),
        HomeStyleSpec("peaks", "Topography", "Stepped mountain contours"),
        HomeStyleSpec("matrix", "Bitfield", "Falling dot-matrix columns"),
        HomeStyleSpec("compass", "Compass", "Surveyor azimuth dial"),
        HomeStyleSpec("spectrum", "Spectrum LED", "Bottom-up square pixel analyzer blocks"),
        HomeStyleSpec("blocks", "Pixel Blocks", "Floating monochrome pixel mosaic"),
        HomeStyleSpec("checker", "Dither Fade", "Gradual bottom-up dithered checker mesh"),
        HomeStyleSpec("horizon", "Scan Horizon", "Minimal OLED scanline band"),
        HomeStyleSpec("terminal_grid", "Micro Grid", "Fine architectural ledger squares"),
    )

    fun find(id: String?): HomeStyleSpec = ALL.firstOrNull { it.id == id } ?: ALL[0]

    private var cachedBitmap: Bitmap? = null
    private var cachedKey: String = ""

    fun clearCache() {
        cachedBitmap = null
        cachedKey = ""
    }

    private fun backdropColors(strength: Int): Pair<Int, Int> {
        val fracFg = when (strength) {
            0 -> 0.14f
            2 -> 0.34f
            else -> 0.23f
        }
        val fracDim = when (strength) {
            0 -> 0.08f
            2 -> 0.20f
            else -> 0.13f
        }
        return ColorMath.blend(Theme.bg, Theme.fg, fracFg) to
            ColorMath.blend(Theme.bg, Theme.dim, fracDim)
    }

    fun getBackdropBitmap(styleId: String, w: Int, h: Int, strength: Int): Bitmap? {
        if (styleId == "plain" || w <= 0 || h <= 0) return null
        val key = "$styleId|$w|$h|${Theme.bg}|${Theme.fg}|${Theme.dim}|$strength"
        if (key == cachedKey && cachedBitmap != null) return cachedBitmap

        val (lineColor, softColor) = backdropColors(strength)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawArtwork(c, styleId, RectF(0f, h * 0.18f, w.toFloat(), h.toFloat()), lineColor, softColor, isThumb = false)
        cachedBitmap = bmp
        cachedKey = key
        return bmp
    }

    /**
     * Draws a full-screen preview of the active Theme background plus the selected style artwork.
     */
    fun drawPreviewBackdrop(canvas: Canvas, styleId: String, w: Float, h: Float, strength: Int) {
        val bgPaint = Paint().apply {
            style = Paint.Style.FILL
            color = Theme.bg
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)
        if (styleId == "plain" || w <= 0f || h <= 0f) return
        val (lineColor, softColor) = backdropColors(strength)
        drawArtwork(canvas, styleId, RectF(0f, h * 0.18f, w, h), lineColor, softColor, isThumb = false)
    }

    /**
     * Renders an opaque full-resolution wallpaper Bitmap suitable for Android's Lock Screen
     * (and Home wallpaper) using the current Theme palette and selected style strength.
     */
    fun renderWallpaperBitmap(styleId: String, w: Int, h: Int, strength: Int): Bitmap {
        val safeW = w.coerceAtLeast(320)
        val safeH = h.coerceAtLeast(480)
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        drawPreviewBackdrop(Canvas(bmp), styleId, safeW.toFloat(), safeH.toFloat(), strength)
        return bmp
    }

    fun drawThumbnail(canvas: Canvas, styleId: String, box: RectF, strokePx: Float) {
        val fillPaint = Paint().apply {
            style = Paint.Style.FILL
            color = Theme.ink
        }
        val strokePaint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = Theme.fg
        }
        canvas.drawRect(box, fillPaint)
        if (styleId == "plain") {
            strokePaint.color = Theme.dim
            canvas.drawLine(box.left + 6f, box.centerY(), box.right - 6f, box.centerY(), strokePaint)
        } else {
            val inner = RectF(box.left + strokePx, box.top + strokePx, box.right - strokePx, box.bottom - strokePx)
            canvas.save()
            canvas.clipRect(inner)
            drawArtwork(canvas, styleId, inner, Theme.fg, Theme.dim, isThumb = true)
            canvas.restore()
        }
        strokePaint.color = Theme.fg
        canvas.drawRect(box, strokePaint)
    }

    private fun drawArtwork(
        canvas: Canvas,
        id: String,
        r: RectF,
        fgCol: Int,
        dimCol: Int,
        isThumb: Boolean,
    ) {
        val w = r.width()
        val h = r.height()
        if (w <= 0f || h <= 0f) return
        val sw = if (isThumb) Theme.dp(1.2f) else Theme.dp(1.8f)

        val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = fgCol }
        val pSoft = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = dimCol }
        val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; color = fgCol }
        val pSoftStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; color = dimCol }

        when (id) {
            "grid" -> {
                val horizonY = r.top + h * 0.56f
                val sunR = min(w, h) * 0.25f
                val sunCx = r.centerX()
                val sunCy = horizonY - sunR * 0.28f
                canvas.save()
                canvas.clipRect(r.left, r.top, r.right, horizonY)
                // Striped sun
                val stripeCount = 6
                val step = (sunR * 2f) / stripeCount
                for (i in 0 until stripeCount) {
                    val sy = (sunCy - sunR) + i * step
                    val gapRatio = 0.18f + (i / stripeCount.toFloat()) * 0.35f
                    canvas.save()
                    canvas.clipRect(r.left, sy, r.right, sy + step * (1f - gapRatio))
                    canvas.drawCircle(sunCx, sunCy, sunR, pSoft)
                    canvas.restore()
                }
                canvas.restore()
                // Horizon line
                canvas.drawLine(r.left, horizonY, r.right, horizonY, pStroke)
                // Perspective floor grid lines
                val rows = 7
                for (i in 1..rows) {
                    val t = (i / rows.toFloat())
                    val ly = horizonY + (r.bottom - horizonY) * (t * t)
                    canvas.drawLine(r.left, ly, r.right, ly, pSoftStroke)
                }
                val rays = 8
                for (i in -rays..rays) {
                    val bx = sunCx + i * (w * 0.14f)
                    val tx = sunCx + i * (w * 0.04f)
                    canvas.drawLine(tx, horizonY, bx, r.bottom, pSoftStroke)
                }
            }

            "skyline" -> {
                val heights = floatArrayOf(0.45f, 0.72f, 0.38f, 0.85f, 0.52f, 0.78f, 0.60f, 0.90f, 0.48f, 0.68f, 0.42f)
                val bw = w / heights.size
                val base = r.bottom
                val winPaint = Paint().apply { style = Paint.Style.FILL; color = if (isThumb) fgCol else Theme.bg }
                for (i in heights.indices) {
                    val left = r.left + i * bw
                    val bh = h * heights[i] * 0.75f
                    val top = base - bh
                    canvas.drawRect(left + 1f, top, left + bw - 1f, base, pSoft)
                    canvas.drawRect(left + 1f, top, left + bw - 1f, base, pStroke)
                    val wCols = 2
                    val wRows = (bh / (bw * 0.42f)).toInt().coerceIn(2, 10)
                    val ww = (bw * 0.20f).coerceAtLeast(1.5f)
                    for (wr in 1 until wRows) {
                        for (wc in 0 until wCols) {
                            if ((i + wr * 3 + wc) % 3 != 0) {
                                val wx = left + bw * (0.24f + wc * 0.36f)
                                val wy = top + wr * (bw * 0.36f)
                                if (wy + ww < base - 2f) {
                                    canvas.drawRect(wx, wy, wx + ww, wy + ww, winPaint)
                                }
                            }
                        }
                    }
                }
            }

            "hills" -> {
                val sunR = min(w, h) * 0.16f
                canvas.drawCircle(r.left + w * 0.68f, r.top + h * 0.34f, sunR, pSoft)
                val hill1 = Path().apply {
                    moveTo(r.left, r.bottom)
                    lineTo(r.left, r.top + h * 0.62f)
                    quadTo(r.left + w * 0.30f, r.top + h * 0.40f, r.left + w * 0.62f, r.top + h * 0.64f)
                    quadTo(r.left + w * 0.84f, r.top + h * 0.76f, r.right, r.top + h * 0.58f)
                    lineTo(r.right, r.bottom)
                    close()
                }
                canvas.drawPath(hill1, pSoft)
                canvas.drawPath(hill1, pStroke)
                val hill2 = Path().apply {
                    moveTo(r.left, r.bottom)
                    lineTo(r.left, r.top + h * 0.76f)
                    quadTo(r.left + w * 0.48f, r.top + h * 0.56f, r.right, r.top + h * 0.74f)
                    lineTo(r.right, r.bottom)
                    close()
                }
                canvas.drawPath(hill2, pFill)
            }

            "moon" -> {
                val seaY = r.top + h * 0.62f
                val moonR = min(w, h) * 0.22f
                val moonCx = r.centerX()
                val moonCy = r.top + h * 0.34f
                canvas.drawCircle(moonCx, moonCy, moonR, pSoft)
                canvas.drawCircle(moonCx, moonCy, moonR, pStroke)
                // Craters / dither shade
                canvas.drawCircle(moonCx - moonR * 0.3f, moonCy - moonR * 0.2f, moonR * 0.18f, pFill)
                canvas.drawCircle(moonCx + moonR * 0.24f, moonCy + moonR * 0.22f, moonR * 0.12f, pFill)

                canvas.drawLine(r.left, seaY, r.right, seaY, pStroke)
                val bars = 6
                for (i in 0 until bars) {
                    val y = seaY + (i + 1) * ((r.bottom - seaY) / (bars + 1))
                    val span = w * (0.34f - i * 0.045f).coerceAtLeast(0.08f)
                    canvas.drawLine(moonCx - span, y, moonCx + span, y, pStroke)
                }
            }

            "rays" -> {
                val cx = r.centerX()
                val cy = r.bottom
                val rad = maxOf(w, h) * 1.15f
                val wedges = 11
                val path = Path()
                for (i in 0 until wedges) {
                    val a1 = Math.toRadians(180.0 + (i * 180.0 / wedges))
                    val a2 = Math.toRadians(180.0 + ((i + 0.5) * 180.0 / wedges))
                    path.reset()
                    path.moveTo(cx, cy)
                    path.lineTo(cx + (cos(a1) * rad).toFloat(), cy + (sin(a1) * rad).toFloat())
                    path.lineTo(cx + (cos(a2) * rad).toFloat(), cy + (sin(a2) * rad).toFloat())
                    path.close()
                    canvas.drawPath(path, pSoft)
                }
                canvas.drawCircle(cx, cy, min(w, h) * 0.18f, pFill)
            }

            "cassette" -> {
                val cw = w * 0.72f
                val ch = cw * 0.62f
                val cl = r.centerX() - cw * 0.5f
                val ct = r.centerY() - ch * 0.5f
                val cr = cl + cw
                val cb = ct + ch
                canvas.drawRect(cl, ct, cr, cb, pSoft)
                canvas.drawRect(cl, ct, cr, cb, pStroke)
                // Inner label rectangle
                val il = cl + cw * 0.10f
                val it = ct + ch * 0.14f
                val ir = cr - cw * 0.10f
                val ib = ct + ch * 0.66f
                canvas.drawRect(il, it, ir, ib, pStroke)
                // Twin reels
                val reelY = (it + ib) * 0.5f + ch * 0.04f
                val reelR = ch * 0.13f
                canvas.drawCircle(cl + cw * 0.30f, reelY, reelR, pStroke)
                canvas.drawCircle(cl + cw * 0.70f, reelY, reelR, pStroke)
                // Window strip between reels
                canvas.drawRect(cl + cw * 0.41f, reelY - reelR * 0.6f, cl + cw * 0.59f, reelY + reelR * 0.6f, pFill)
                // Bottom trapezoid
                val trap = Path().apply {
                    moveTo(cl + cw * 0.22f, cb)
                    lineTo(cl + cw * 0.28f, cb - ch * 0.20f)
                    lineTo(cr - cw * 0.28f, cb - ch * 0.20f)
                    lineTo(cr - cw * 0.22f, cb)
                    close()
                }
                canvas.drawPath(trap, pStroke)
            }

            "floppy" -> {
                val sz = min(w, h) * 0.68f
                val fl = r.centerX() - sz * 0.5f
                val ft = r.centerY() - sz * 0.5f
                val fr = fl + sz
                val fb = ft + sz
                val bevel = sz * 0.14f
                val body = Path().apply {
                    moveTo(fl, ft)
                    lineTo(fr - bevel, ft)
                    lineTo(fr, ft + bevel)
                    lineTo(fr, fb)
                    lineTo(fl, fb)
                    close()
                }
                canvas.drawPath(body, pSoft)
                canvas.drawPath(body, pStroke)
                // Metal shutter top
                val shL = fl + sz * 0.24f
                val shR = fr - sz * 0.18f
                val shB = ft + sz * 0.34f
                canvas.drawRect(shL, ft, shR, shB, pStroke)
                canvas.drawRect(shR - sz * 0.16f, ft + sz * 0.06f, shR - sz * 0.05f, shB - sz * 0.06f, pFill)
                // Bottom label box
                val lblL = fl + sz * 0.14f
                val lblR = fr - sz * 0.14f
                val lblT = ft + sz * 0.48f
                canvas.drawRect(lblL, lblT, lblR, fb, pStroke)
                canvas.drawLine(lblL + sz * 0.08f, lblT + sz * 0.18f, lblR - sz * 0.08f, lblT + sz * 0.18f, pSoftStroke)
                canvas.drawLine(lblL + sz * 0.08f, lblT + sz * 0.32f, lblR - sz * 0.08f, lblT + sz * 0.32f, pSoftStroke)
            }

            "equaliser" -> {
                val cols = 9
                val levels = intArrayOf(3, 5, 8, 6, 9, 5, 7, 4, 2)
                val pad = w * 0.14f
                val gap = (w - pad * 2f) * 0.03f
                val cw = ((w - pad * 2f) - gap * (cols - 1)) / cols
                val segGap = h * 0.025f
                val segH = (h * 0.68f - segGap * 8f) / 9f
                val bot = r.bottom - h * 0.14f
                for (c in 0 until cols) {
                    val l = r.left + pad + c * (cw + gap)
                    for (s in 0 until levels[c]) {
                        val b = bot - s * (segH + segGap)
                        canvas.drawRect(l, b - segH, l + cw, b, pFill)
                    }
                }
            }

            "telly" -> {
                val tw = w * 0.68f
                val th = tw * 0.72f
                val tl = r.centerX() - tw * 0.5f
                val tt = r.centerY() - th * 0.42f
                // Antennas
                canvas.drawLine(r.centerX(), tt, r.centerX() - tw * 0.22f, tt - th * 0.26f, pStroke)
                canvas.drawLine(r.centerX(), tt, r.centerX() + tw * 0.22f, tt - th * 0.26f, pStroke)
                canvas.drawRect(tl, tt, tl + tw, tt + th, pSoft)
                canvas.drawRect(tl, tt, tl + tw, tt + th, pStroke)
                val scL = tl + tw * 0.08f
                val scT = tt + th * 0.10f
                val scR = tl + tw * 0.76f
                val scB = tt + th * 0.88f
                canvas.drawRect(scL, scT, scR, scB, pStroke)
                val stripes = 5
                val stW = (scR - scL) / stripes
                for (i in 0 until stripes) {
                    if (i % 2 == 0) {
                        canvas.drawRect(scL + i * stW, scT, scL + (i + 1) * stW, scB * 0.78f + scT * 0.22f, pFill)
                    }
                }
                // Knobs on right bezel
                val kx = (scR + tl + tw) * 0.5f
                canvas.drawCircle(kx, tt + th * 0.30f, tw * 0.055f, pFill)
                canvas.drawCircle(kx, tt + th * 0.52f, tw * 0.055f, pFill)
            }

            "cubes" -> {
                val stepX = (w / 5f).coerceAtLeast(10f)
                val stepY = stepX * 0.65f
                val cols = (w / stepX).roundToInt() + 2
                val rows = (h / stepY).roundToInt() + 2
                for (row in 0 until rows) {
                    val offset = if (row % 2 == 0) 0f else stepX * 0.5f
                    for (col in -1 until cols) {
                        val cx = r.left + col * stepX + offset
                        val cy = r.top + row * stepY
                        val p = Path().apply {
                            moveTo(cx, cy - stepY * 0.5f)
                            lineTo(cx + stepX * 0.5f, cy)
                            lineTo(cx, cy + stepY * 0.5f)
                            lineTo(cx - stepX * 0.5f, cy)
                            close()
                        }
                        canvas.drawPath(p, pSoft)
                        canvas.drawPath(p, pSoftStroke)
                    }
                }
            }

            "globe" -> {
                val rad = min(w, h) * 0.34f
                val cx = r.centerX()
                val cy = r.centerY()
                canvas.drawCircle(cx, cy, rad, pSoft)
                canvas.drawCircle(cx, cy, rad, pStroke)
                canvas.drawLine(cx - rad, cy, cx + rad, cy, pStroke)
                canvas.drawLine(cx, cy - rad, cx, cy + rad, pStroke)
                // Latitude lines
                canvas.drawOval(RectF(cx - rad * 0.85f, cy - rad * 0.45f, cx + rad * 0.85f, cy + rad * 0.45f), pSoftStroke)
                // Longitude ellipses
                canvas.drawOval(RectF(cx - rad * 0.48f, cy - rad, cx + rad * 0.48f, cy + rad), pStroke)
            }

            "radar" -> {
                val cx = r.centerX()
                val cy = r.centerY()
                val maxR = min(w, h) * 0.42f
                // Sweep sector
                canvas.drawArc(RectF(cx - maxR, cy - maxR, cx + maxR, cy + maxR), -68f, 48f, true, pSoft)
                // Range rings
                for (ring in 1..4) {
                    val rr = maxR * (ring / 4f)
                    canvas.drawCircle(cx, cy, rr, if (ring == 4) pStroke else pSoftStroke)
                }
                // Crosshairs & diagonals
                canvas.drawLine(cx - maxR, cy, cx + maxR, cy, pSoftStroke)
                canvas.drawLine(cx, cy - maxR, cx, cy + maxR, pSoftStroke)
                val diag = maxR * 0.707f
                canvas.drawLine(cx - diag, cy - diag, cx + diag, cy + diag, pSoftStroke)
                canvas.drawLine(cx - diag, cy + diag, cx + diag, cy - diag, pSoftStroke)
                // Blips
                val dotR = (maxR * 0.045f).coerceAtLeast(1.8f)
                canvas.drawCircle(cx + maxR * 0.34f, cy - maxR * 0.46f, dotR, pFill)
                canvas.drawCircle(cx - maxR * 0.52f, cy + maxR * 0.18f, dotR * 0.85f, pFill)
                canvas.drawCircle(cx + maxR * 0.18f, cy + maxR * 0.62f, dotR * 0.75f, pStroke)
            }

            "circuit" -> {
                val cx = r.centerX()
                val cy = r.centerY()
                val chipSz = min(w, h) * 0.24f
                val cl = cx - chipSz * 0.5f
                val ct = cy - chipSz * 0.5f
                val cr = cx + chipSz * 0.5f
                val cb = cy + chipSz * 0.5f
                canvas.drawRect(cl, ct, cr, cb, pSoft)
                canvas.drawRect(cl, ct, cr, cb, pStroke)
                canvas.drawCircle(cl + chipSz * 0.2f, ct + chipSz * 0.2f, chipSz * 0.08f, pFill)

                val padR = (min(w, h) * 0.025f).coerceAtLeast(1.6f)
                val pins = 4
                for (i in 0 until pins) {
                    val frac = (i + 0.5f) / pins
                    val px = cl + chipSz * frac
                    val py = ct + chipSz * frac
                    val off = (i - 1.5f) * w * 0.12f
                    // Top & bottom traces
                    val topMid = ct - h * (0.09f + (i % 2) * 0.05f)
                    val topPath = Path().apply {
                        moveTo(px, ct)
                        lineTo(px, topMid)
                        lineTo(px + off, topMid - h * 0.09f)
                        lineTo(px + off, r.top + h * 0.08f)
                    }
                    canvas.drawPath(topPath, pSoftStroke)
                    canvas.drawCircle(px + off, r.top + h * 0.08f, padR, pStroke)

                    val botMid = cb + h * (0.09f + ((i + 1) % 2) * 0.05f)
                    val botPath = Path().apply {
                        moveTo(px, cb)
                        lineTo(px, botMid)
                        lineTo(px + off, botMid + h * 0.09f)
                        lineTo(px + off, r.bottom - h * 0.08f)
                    }
                    canvas.drawPath(botPath, pSoftStroke)
                    canvas.drawCircle(px + off, r.bottom - h * 0.08f, padR, pFill)

                    // Side traces
                    val lx = cl - w * (0.10f + (i % 2) * 0.06f)
                    canvas.drawLine(cl, py, lx, py, pSoftStroke)
                    canvas.drawCircle(lx, py, padR, pFill)

                    val rx = cr + w * (0.10f + ((i + 1) % 2) * 0.06f)
                    canvas.drawLine(cr, py, rx, py, pSoftStroke)
                    canvas.drawCircle(rx, py, padR, pStroke)
                }
            }

            "vinyl" -> {
                val discR = min(w, h) * 0.36f
                val cx = r.centerX() - w * 0.04f
                val cy = r.centerY()
                canvas.drawCircle(cx, cy, discR, pSoft)
                canvas.drawCircle(cx, cy, discR, pStroke)
                for (g in 1..4) {
                    canvas.drawCircle(cx, cy, discR * (0.38f + g * 0.13f), pSoftStroke)
                }
                canvas.drawCircle(cx, cy, discR * 0.30f, pFill)
                canvas.drawCircle(cx, cy, discR * 0.06f, pSoft)
                // Tonearm anchored top-right
                val pivotX = r.right - w * 0.14f
                val pivotY = r.top + h * 0.22f
                canvas.drawCircle(pivotX, pivotY, discR * 0.12f, pStroke)
                val elbowX = pivotX - w * 0.04f
                val elbowY = cy + discR * 0.08f
                val headX = cx + discR * 0.44f
                val headY = cy + discR * 0.26f
                canvas.drawLine(pivotX, pivotY, elbowX, elbowY, pStroke)
                canvas.drawLine(elbowX, elbowY, headX, headY, pStroke)
                canvas.drawRect(headX - discR * 0.08f, headY - discR * 0.04f, headX + discR * 0.04f, headY + discR * 0.05f, pFill)
            }

            "waves" -> {
                val lines = 7
                val stepY = h * 0.72f / lines
                val baseStart = r.top + h * 0.18f
                val wavePath = Path()
                val segs = 36
                for (l in 0 until lines) {
                    val baseY = baseStart + l * stepY
                    val amp = h * (0.045f + (l % 3) * 0.015f)
                    val freq = 1.6f + l * 0.28f
                    val phase = l * 0.85f
                    wavePath.reset()
                    for (s in 0..segs) {
                        val t = s / segs.toFloat()
                        val px = r.left + w * t
                        val py = baseY + sin(t * freq * Math.PI * 2.0 + phase).toFloat() * amp
                        if (s == 0) wavePath.moveTo(px, py) else wavePath.lineTo(px, py)
                    }
                    canvas.drawPath(wavePath, if (l % 2 == 0) pStroke else pSoftStroke)
                }
            }

            "stars" -> {
                // Cosmic constellation field + ringed planet
                val px = r.left + w * 0.68f
                val py = r.top + h * 0.34f
                val pr = min(w, h) * 0.12f
                canvas.drawCircle(px, py, pr, pSoft)
                canvas.drawCircle(px, py, pr, pStroke)
                canvas.save()
                canvas.rotate(-22f, px, py)
                canvas.drawOval(RectF(px - pr * 2.1f, py - pr * 0.42f, px + pr * 2.1f, py + pr * 0.42f), pStroke)
                canvas.restore()

                val pts = arrayOf(
                    0.18f to 0.24f, 0.32f to 0.18f, 0.42f to 0.32f, 0.26f to 0.44f,
                    0.16f to 0.64f, 0.38f to 0.72f, 0.56f to 0.62f, 0.78f to 0.74f,
                    0.84f to 0.52f, 0.52f to 0.18f, 0.22f to 0.84f, 0.66f to 0.86f,
                )
                // Constellation edges
                val edges = arrayOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 4 to 5, 5 to 6, 6 to 7, 7 to 8)
                for ((a, b) in edges) {
                    canvas.drawLine(
                        r.left + w * pts[a].first, r.top + h * pts[a].second,
                        r.left + w * pts[b].first, r.top + h * pts[b].second,
                        pSoftStroke,
                    )
                }
                for (i in pts.indices) {
                    val sx = r.left + w * pts[i].first
                    val sy = r.top + h * pts[i].second
                    val sr = if (i % 3 == 0) min(w, h) * 0.025f else min(w, h) * 0.014f
                    if (i % 3 == 0) {
                        canvas.drawLine(sx - sr, sy, sx + sr, sy, pStroke)
                        canvas.drawLine(sx, sy - sr, sx, sy + sr, pStroke)
                    } else {
                        canvas.drawCircle(sx, sy, sr, pFill)
                    }
                }
            }

            "peaks" -> {
                val layers = 5
                val path = Path()
                for (l in 0 until layers) {
                    val baseY = r.top + h * (0.34f + l * 0.13f)
                    val amp = h * (0.09f - l * 0.01f)
                    path.reset()
                    path.moveTo(r.left, r.bottom)
                    path.lineTo(r.left, baseY)
                    val cols = 6
                    for (c in 1..cols) {
                        val t = c / cols.toFloat()
                        val px = r.left + w * t
                        val hShift = (((c * 3 + l * 5) % 7) - 3) / 3f
                        val py = baseY + hShift * amp
                        path.lineTo(px, py)
                    }
                    path.lineTo(r.right, r.bottom)
                    path.close()
                    canvas.drawPath(path, pSoft)
                    canvas.drawPath(path, if (l >= 3) pStroke else pSoftStroke)
                }
            }

            "matrix" -> {
                val cols = if (isThumb) 6 else 10
                val cw = w / cols
                val block = (cw * 0.48f).coerceAtLeast(2f)
                val stepY = block * 1.45f
                val rows = (h / stepY).roundToInt().coerceIn(4, 28)
                for (c in 0 until cols) {
                    val x = r.left + c * cw + (cw - block) * 0.5f
                    val startRow = (c * 3) % 5
                    val len = 3 + (c * 5) % (rows - 2).coerceAtLeast(2)
                    for (row in startRow until minOf(rows, startRow + len)) {
                        val y = r.top + row * stepY
                        val p = if (row == startRow + len - 1) pFill else pSoft
                        canvas.drawRect(x, y, x + block, y + block, p)
                    }
                }
            }

            "compass" -> {
                val cx = r.centerX()
                val cy = r.centerY()
                val rad = min(w, h) * 0.36f
                canvas.drawCircle(cx, cy, rad, pSoft)
                canvas.drawCircle(cx, cy, rad, pStroke)
                canvas.drawCircle(cx, cy, rad * 0.72f, pSoftStroke)
                // Ticks around dial
                val ticks = 24
                for (i in 0 until ticks) {
                    val a = i * (Math.PI * 2.0 / ticks)
                    val inner = if (i % 6 == 0) rad * 0.80f else rad * 0.88f
                    canvas.drawLine(
                        cx + (cos(a) * inner).toFloat(),
                        cy + (sin(a) * inner).toFloat(),
                        cx + (cos(a) * rad).toFloat(),
                        cy + (sin(a) * rad).toFloat(),
                        if (i % 6 == 0) pStroke else pSoftStroke,
                    )
                }
                // 4-point compass star
                val outer = rad * 0.68f
                val waist = rad * 0.14f
                val star = Path().apply {
                    moveTo(cx, cy - outer)
                    lineTo(cx + waist, cy - waist)
                    lineTo(cx + outer, cy)
                    lineTo(cx + waist, cy + waist)
                    lineTo(cx, cy + outer)
                    lineTo(cx - waist, cy + waist)
                    lineTo(cx - outer, cy)
                    lineTo(cx - waist, cy - waist)
                    close()
                }
                canvas.drawPath(star, pStroke)
                // North pointer fill
                val north = Path().apply {
                    moveTo(cx, cy - outer)
                    lineTo(cx + waist, cy - waist)
                    lineTo(cx, cy)
                    lineTo(cx - waist, cy - waist)
                    close()
                }
                canvas.drawPath(north, pFill)
            }

            "spectrum" -> {
                val cols = if (isThumb) 6 else 10
                val cw = w / cols
                val block = (cw * 0.54f).coerceAtLeast(2f)
                val stepY = cw * 0.92f
                val maxRows = ((h * 0.88f) / stepY).toInt().coerceIn(3, 14)
                val weights = floatArrayOf(0.55f, 0.72f, 0.36f, 0.48f, 0.78f, 0.92f, 0.44f, 0.68f, 0.38f, 0.62f)
                val bot = r.bottom - (cw - block) * 0.5f
                for (c in 0 until cols) {
                    val x = r.left + c * cw + (cw - block) * 0.5f
                    val colH = (maxRows * weights[c % weights.size]).roundToInt().coerceIn(2, maxRows)
                    for (row in 0 until colH) {
                        val yBot = bot - row * stepY
                        val p = if (row == colH - 1 && c == 5) pFill else pSoft
                        canvas.drawRect(x, yBot - block, x + block, yBot, p)
                    }
                }
            }

            "blocks" -> {
                val cols = if (isThumb) 6 else 9
                val cw = w / cols
                val block = (cw * 0.56f).coerceAtLeast(2f)
                val rows = (h / cw).toInt().coerceIn(4, 16)
                for (row in 0 until rows) {
                    val density = 0.2f + (row / rows.toFloat()) * 0.6f
                    for (c in 0 until cols) {
                        val hash = ((c * 17 + row * 31) % 10) / 10f
                        if (hash < density) {
                            val x = r.left + c * cw + (cw - block) * 0.5f
                            val y = r.top + row * cw + (cw - block) * 0.5f
                            val p = if ((c + row * 7) % 11 == 0) pFill else pSoft
                            canvas.drawRect(x, y, x + block, y + block, p)
                        }
                    }
                }
            }

            "checker" -> {
                val cols = if (isThumb) 8 else 14
                val cell = w / cols
                val rows = (h / cell).toInt().coerceIn(6, 26)
                for (row in 0 until rows) {
                    val yFrac = row / rows.toFloat()
                    if (yFrac < 0.25f) continue
                    for (c in 0 until cols) {
                        if ((row + c) % 2 == 0 && (yFrac > 0.55f || (c * 3 + row) % 3 == 0)) {
                            val x = r.left + c * cell
                            val y = r.top + row * cell
                            canvas.drawRect(x + 1f, y + 1f, x + cell - 1f, y + cell - 1f, pSoft)
                        }
                    }
                }
            }

            "horizon" -> {
                val startY = r.top + h * 0.56f
                val step = if (isThumb) Theme.dp(2.5f) else Theme.dp(4f)
                var y = startY
                var idx = 0
                while (y < r.bottom) {
                    canvas.drawLine(r.left, y, r.right, y, if (idx % 3 == 0) pStroke else pSoftStroke)
                    y += step
                    idx++
                }
            }

            "terminal_grid" -> {
                val step = if (isThumb) (w / 6f).coerceAtLeast(5f) else Theme.dp(28f)
                var x = r.left + step * 0.5f
                while (x < r.right) {
                    canvas.drawLine(x, r.top, x, r.bottom, pSoftStroke)
                    x += step
                }
                var y = r.top + step * 0.5f
                while (y < r.bottom) {
                    canvas.drawLine(r.left, y, r.right, y, pSoftStroke)
                    y += step
                }
            }
        }
    }
}

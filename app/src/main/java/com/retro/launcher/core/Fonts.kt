package com.retro.launcher.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.roundToInt

/**
 * Loads bundled subsetted fonts once and draws crisp pixel primitives.
 */
object Fonts {
    lateinit var plexMono: Typeface
        private set
    lateinit var silkscreen: Typeface
        private set

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val assets = context.applicationContext.assets
        plexMono = Typeface.createFromAsset(assets, "fonts/plex_mono.ttf")
        silkscreen = Typeface.createFromAsset(assets, "fonts/silkscreen.ttf")
        initialized = true
    }

    fun applyMono(paint: Paint, sizePx: Float, color: Int): Paint = paint.apply {
        typeface = plexMono
        textSize = sizePx
        this.color = color
        isAntiAlias = true
        isFilterBitmap = true
        letterSpacing = 0f
    }

    fun applyPixel(paint: Paint, sizePx: Float, color: Int, spacingEm: Float = 0f): Paint = paint.apply {
        typeface = silkscreen
        textSize = sizePx
        this.color = color
        isAntiAlias = true
        isFilterBitmap = true
        letterSpacing = spacingEm
    }

    fun drawPixelText(canvas: Canvas, text: String, x: Float, baselineY: Float, paint: Paint) {
        canvas.drawText(text, x.roundToInt().toFloat(), baselineY.roundToInt().toFloat(), paint)
    }

    /** Crisp right-pointing pixel triangle (▸). */
    fun drawPixelTriangleRight(canvas: Canvas, rightX: Float, centerY: Float, sizePx: Float, paint: Paint) {
        val h = sizePx.roundToInt().coerceAtLeast(5)
        val half = h / 2
        val cols = (half + 1).coerceAtLeast(3)
        val xEnd = rightX.roundToInt()
        val cy = centerY.roundToInt()
        val oldStyle = paint.style
        val oldAa = paint.isAntiAlias
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = false
        for (col in 0 until cols) {
            val span = (cols - 1 - col)
            val x0 = (xEnd - cols + col).toFloat()
            val y0 = (cy - span).toFloat()
            val y1 = (cy + span + 1).toFloat()
            canvas.drawRect(x0, y0, x0 + 1f, y1, paint)
        }
        paint.style = oldStyle
        paint.isAntiAlias = oldAa
    }

    /** Crisp back chevron (<) for screen titles. */
    fun drawBackChevron(canvas: Canvas, cx: Float, cy: Float, armPx: Float, strokePx: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldCap = paint.strokeCap
        val oldJoin = paint.strokeJoin
        val oldAa = paint.isAntiAlias
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokePx
        paint.strokeCap = Paint.Cap.SQUARE
        paint.strokeJoin = Paint.Join.MITER
        paint.isAntiAlias = true
        val dx = armPx * 0.55f
        val dy = armPx * 0.72f
        canvas.drawLine(cx + dx, cy - dy, cx - dx, cy, paint)
        canvas.drawLine(cx - dx, cy, cx + dx, cy + dy, paint)
        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.strokeCap = oldCap
        paint.strokeJoin = oldJoin
        paint.isAntiAlias = oldAa
    }

    /** Crisp checkmark inside a checkbox. */
    fun drawCheckmark(canvas: Canvas, left: Float, top: Float, size: Float, strokePx: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldCap = paint.strokeCap
        val oldAa = paint.isAntiAlias
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokePx
        paint.strokeCap = Paint.Cap.SQUARE
        paint.isAntiAlias = true
        val x1 = left + size * 0.24f
        val y1 = top + size * 0.53f
        val x2 = left + size * 0.44f
        val y2 = top + size * 0.73f
        val x3 = left + size * 0.78f
        val y3 = top + size * 0.28f
        canvas.drawLine(x1, y1, x2, y2, paint)
        canvas.drawLine(x2, y2, x3, y3, paint)
        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.strokeCap = oldCap
        paint.isAntiAlias = oldAa
    }

    /** Three-bar drag handle (≡). */
    fun drawDragHandle(canvas: Canvas, left: Float, cy: Float, w: Float, h: Float, strokePx: Float, paint: Paint) {
        val halfH = (h * 0.5f).roundToInt().toFloat()
        val cySnap = cy.roundToInt().toFloat()
        val x0 = left.roundToInt().toFloat()
        val x1 = (left + w).roundToInt().toFloat()
        val oldStyle = paint.style
        paint.style = Paint.Style.FILL
        val halfS = (strokePx * 0.5f)
        for (dy in floatArrayOf(-halfH, 0f, halfH)) {
            val y = cySnap + dy
            canvas.drawRect(x0, (y - halfS).roundToInt().toFloat(), x1, (y + halfS).roundToInt().toFloat().coerceAtLeast(y - halfS + 1f), paint)
        }
        paint.style = oldStyle
    }

    /** Magnifier glyph for drawer search bar. */
    fun drawMagnifier(canvas: Canvas, cx: Float, cy: Float, r: Float, strokePx: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldCap = paint.strokeCap
        val oldAa = paint.isAntiAlias
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokePx
        paint.strokeCap = Paint.Cap.SQUARE
        paint.isAntiAlias = true
        val circleCx = cx - r * 0.2f
        val circleCy = cy - r * 0.2f
        val cr = r * 0.72f
        canvas.drawCircle(circleCx, circleCy, cr, paint)
        val diag = cr * 0.72f
        canvas.drawLine(circleCx + diag, circleCy + diag, cx + r, cy + r, paint)
        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.strokeCap = oldCap
        paint.isAntiAlias = oldAa
    }

    /** Pixel battery icon for LCD pager header. */
    fun drawBattery(canvas: Canvas, right: Float, top: Float, w: Float, h: Float, pct: Int, strokePx: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldAa = paint.isAntiAlias
        paint.isAntiAlias = false
        val nubW = (strokePx * 1.4f).roundToInt().toFloat().coerceAtLeast(2f)
        val bodyLeft = (right - w).roundToInt().toFloat()
        val bodyRight = (right - nubW).roundToInt().toFloat()
        val bodyTop = top.roundToInt().toFloat()
        val bodyBot = (top + h).roundToInt().toFloat()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokePx
        canvas.drawRect(bodyLeft, bodyTop, bodyRight, bodyBot, paint)

        paint.style = Paint.Style.FILL
        val nubTop = (bodyTop + h * 0.28f).roundToInt().toFloat()
        val nubBot = (bodyBot - h * 0.28f).roundToInt().toFloat()
        canvas.drawRect(bodyRight, nubTop, right.roundToInt().toFloat(), nubBot, paint)

        // 4 pixel segments inside
        val pad = (strokePx * 1.5f).roundToInt().toFloat()
        val innerL = bodyLeft + pad
        val innerR = bodyRight - pad
        val innerT = bodyTop + pad
        val innerB = bodyBot - pad
        val segs = 4
        val gap = (strokePx * 0.8f).roundToInt().toFloat().coerceAtLeast(2f)
        val segW = ((innerR - innerL) - gap * (segs - 1)) / segs
        val filled = when {
            pct <= 5 -> 0
            pct <= 25 -> 1
            pct <= 50 -> 2
            pct <= 80 -> 3
            else -> 4
        }
        for (i in 0 until filled) {
            val sx0 = (innerL + i * (segW + gap)).roundToInt().toFloat()
            val sx1 = (sx0 + segW).roundToInt().toFloat()
            if (sx1 > sx0) canvas.drawRect(sx0, innerT, sx1, innerB, paint)
        }

        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.isAntiAlias = oldAa
    }

    /** Crisp 8-tooth vector gear icon for Settings sign. */
    fun drawSettingsGear(canvas: Canvas, cx: Float, cy: Float, radius: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldCap = paint.strokeCap
        val oldAa = paint.isAntiAlias
        paint.isAntiAlias = true

        paint.style = Paint.Style.STROKE
        val ringR = radius * 0.62f
        paint.strokeWidth = (radius * 0.25f).coerceAtLeast(2f)
        canvas.drawCircle(cx, cy, ringR, paint)

        paint.strokeCap = Paint.Cap.SQUARE
        paint.strokeWidth = (radius * 0.24f).coerceAtLeast(2f)
        val innerT = radius * 0.72f
        val outerT = radius * 1.0f
        for (i in 0 until 8) {
            val angle = i * (Math.PI / 4.0)
            val cosA = kotlin.math.cos(angle).toFloat()
            val sinA = kotlin.math.sin(angle).toFloat()
            canvas.drawLine(
                cx + cosA * innerT,
                cy + sinA * innerT,
                cx + cosA * outerT,
                cy + sinA * outerT,
                paint,
            )
        }

        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.strokeCap = oldCap
        paint.isAntiAlias = oldAa
    }

    /** Crisp retro padlock glyph for Home layout lock/unlock indicator. */
    fun drawLockGlyph(canvas: Canvas, cx: Float, cy: Float, sizePx: Float, unlocked: Boolean, paint: Paint) {
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldAa = paint.isAntiAlias
        paint.isAntiAlias = true
        val stroke = (sizePx * 0.16f).coerceAtLeast(1.8f)

        val bodyW = sizePx * 0.78f
        val bodyH = sizePx * 0.54f
        val bodyL = cx - bodyW * 0.5f
        val bodyR = cx + bodyW * 0.5f
        val bodyT = cy - sizePx * 0.04f
        val bodyB = bodyT + bodyH

        // Body
        paint.style = if (unlocked) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = stroke
        canvas.drawRect(bodyL, bodyT, bodyR, bodyB, paint)

        // Shackle
        paint.style = Paint.Style.STROKE
        val shackleR = bodyW * 0.30f
        val shackleShift = if (unlocked) bodyW * 0.18f else 0f
        val sCx = cx + shackleShift
        val arcRect = android.graphics.RectF(sCx - shackleR, cy - sizePx * 0.48f, sCx + shackleR, bodyT + shackleR * 0.6f)
        canvas.drawArc(arcRect, 180f, 180f, false, paint)
        canvas.drawLine(sCx - shackleR, bodyT - sizePx * 0.12f, sCx - shackleR, bodyT, paint)
        if (!unlocked) {
            canvas.drawLine(sCx + shackleR, bodyT - sizePx * 0.12f, sCx + shackleR, bodyT, paint)
        }

        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.isAntiAlias = oldAa
    }

    /** Crisp monochrome cloud outline glyph for weather temperature indicator. */
    fun drawCloudGlyph(canvas: Canvas, cx: Float, cy: Float, sizePx: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldJoin = paint.strokeJoin
        val oldCap = paint.strokeCap
        val oldAa = paint.isAntiAlias

        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (sizePx * 0.13f).coerceAtLeast(1.8f)
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND

        val u = sizePx / 12f
        val path = android.graphics.Path().apply {
            moveTo(cx + 4.0f * u, cy + 3.5f * u)
            lineTo(cx - 3.8f * u, cy + 3.5f * u)
            cubicTo(
                cx - 6.8f * u, cy + 3.5f * u,
                cx - 6.8f * u, cy - 0.8f * u,
                cx - 3.8f * u, cy - 0.8f * u,
            )
            cubicTo(
                cx - 3.8f * u, cy - 5.2f * u,
                cx + 2.0f * u, cy - 5.2f * u,
                cx + 2.4f * u, cy - 1.4f * u,
            )
            cubicTo(
                cx + 6.4f * u, cy - 1.4f * u,
                cx + 6.4f * u, cy + 3.5f * u,
                cx + 4.0f * u, cy + 3.5f * u,
            )
            close()
        }
        canvas.drawPath(path, paint)

        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.strokeJoin = oldJoin
        paint.strokeCap = oldCap
        paint.isAntiAlias = oldAa
    }

    /** Crisp monochrome smartphone outline glyph for phone temperature indicator. */
    fun drawPhoneGlyph(canvas: Canvas, cx: Float, cy: Float, sizePx: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldCap = paint.strokeCap
        val oldAa = paint.isAntiAlias

        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        val stroke = (sizePx * 0.13f).coerceAtLeast(1.8f)
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.ROUND

        val w = sizePx * 0.60f
        val h = sizePx * 0.96f
        val left = cx - w * 0.5f
        val right = cx + w * 0.5f
        val top = cy - h * 0.5f
        val bot = cy + h * 0.5f
        val cornerR = (sizePx * 0.11f).coerceAtLeast(1.5f)
        canvas.drawRoundRect(left, top, right, bot, cornerR, cornerR, paint)

        // Top earpiece slit and bottom home bar
        canvas.drawLine(cx - w * 0.16f, top + h * 0.17f, cx + w * 0.16f, top + h * 0.17f, paint)
        canvas.drawLine(cx - w * 0.14f, bot - h * 0.17f, cx + w * 0.14f, bot - h * 0.17f, paint)

        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.strokeCap = oldCap
        paint.isAntiAlias = oldAa
    }
}

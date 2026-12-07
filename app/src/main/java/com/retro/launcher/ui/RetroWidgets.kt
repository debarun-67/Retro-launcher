package com.retro.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Theme
import kotlin.math.roundToInt

object DrawKit {
    fun drawCrispBorder(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, strokePx: Float, paint: Paint) {
        val half = strokePx * 0.5f
        val oldStyle = paint.style
        val oldStroke = paint.strokeWidth
        val oldAa = paint.isAntiAlias
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokePx
        paint.isAntiAlias = false
        canvas.drawRect(
            l.roundToInt() + half,
            t.roundToInt() + half,
            r.roundToInt() - half,
            b.roundToInt() - half,
            paint,
        )
        paint.style = oldStyle
        paint.strokeWidth = oldStroke
        paint.isAntiAlias = oldAa
    }

    fun drawDottedHLine(canvas: Canvas, x0: Float, x1: Float, y: Float, dotSize: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldAa = paint.isAntiAlias
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = false
        val step = dotSize * 2f
        val top = (y - dotSize * 0.5f).roundToInt().toFloat()
        val bot = top + dotSize
        var x = x0.roundToInt().toFloat()
        val end = x1.roundToInt().toFloat()
        while (x + dotSize <= end) {
            canvas.drawRect(x, top, x + dotSize, bot, paint)
            x += step
        }
        paint.style = oldStyle
        paint.isAntiAlias = oldAa
    }

    fun drawDottedVLine(canvas: Canvas, x: Float, y0: Float, y1: Float, dotSize: Float, paint: Paint) {
        val oldStyle = paint.style
        val oldAa = paint.isAntiAlias
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = false
        val step = dotSize * 2f
        val left = (x - dotSize * 0.5f).roundToInt().toFloat()
        val right = left + dotSize
        var y = y0.roundToInt().toFloat()
        val end = y1.roundToInt().toFloat()
        while (y + dotSize <= end) {
            canvas.drawRect(left, y, right, y + dotSize, paint)
            y += step
        }
        paint.style = oldStyle
        paint.isAntiAlias = oldAa
    }

    fun drawHeader(
        canvas: Canvas,
        width: Float,
        topInset: Int,
        title: String,
        showBack: Boolean,
        textPaint: Paint,
        iconPaint: Paint,
        backHitOut: RectF,
    ): Float {
        val margin = Theme.screenMarginH
        val headerH = Theme.dp(46f)
        val top = topInset.toFloat() + Theme.dp(8f)
        val cy = top + headerH * 0.5f

        Fonts.applyMono(textPaint, Theme.titleTextPx, Theme.fg)
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) * 0.5f

        if (showBack) {
            val chevronCx = margin + Theme.dp(10f)
            iconPaint.color = Theme.fg
            Fonts.drawBackChevron(canvas, chevronCx, cy, Theme.dp(9f), Theme.borderPx * 1.15f, iconPaint)
            val titleX = margin + Theme.dp(28f)
            canvas.drawText(title, titleX, baseline, textPaint)
            backHitOut.set(0f, top - Theme.dp(8f), titleX + Theme.dp(24f), top + headerH + Theme.dp(4f))
        } else {
            canvas.drawText(title, margin, baseline, textPaint)
            backHitOut.setEmpty()
        }
        return top + headerH
    }
}

/**
 * Retro bordered input overlay for numeric Focus code, custom app rename, and weather lat/lon.
 */
class RetroInputOverlay(
    context: Context,
    private val title: String,
    private val hint: String,
    initial: String,
    numericOnly: Boolean,
    private val allowEmpty: Boolean,
    private val onConfirm: (String) -> Unit,
    private val onCancel: () -> Unit,
) : FrameLayout(context) {
    private val editText: EditText
    private val cardPaint = Paint()
    private val scrimPaint = Paint()
    private val textPaint = Paint()
    private val okRect = RectF()
    private val cancelRect = RectF()
    private val clearRect = RectF()
    private val cardRect = RectF()

    init {
        setWillNotDraw(false)
        isClickable = true
        isFocusable = true

        editText = EditText(context).apply {
            background = null
            typeface = Fonts.plexMono
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            includeFontPadding = false
            setTextColor(Theme.fg)
            setHintTextColor(Theme.dim)
            setHint(this@RetroInputOverlay.hint)
            setText(initial)
            setSelection(initial.length)
            isSingleLine = true
            inputType = if (numericOnly) {
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            } else {
                InputType.TYPE_CLASS_TEXT
            }
            setPadding(Theme.snapInt(10f), 0, Theme.snapInt(10f), 0)
        }
        addView(editText, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val cardW = w - Theme.screenMarginH * 2f
        val pad = Theme.cardPad
        val ew = (cardW - pad * 2f).roundToInt().coerceAtLeast(10)
        val eh = Theme.snapInt(44f)
        editText.measure(
            MeasureSpec.makeMeasureSpec(ew, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(eh, MeasureSpec.EXACTLY),
        )
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val w = (right - left).toFloat()
        val h = (bottom - top).toFloat()
        val cardW = w - Theme.screenMarginH * 2f
        val cardH = Theme.dp(178f)
        val cx = Theme.screenMarginH
        val cy = (h - cardH) * 0.4f
        cardRect.set(cx, cy, cx + cardW, cy + cardH)

        val pad = Theme.cardPad
        val inputTop = (cy + Theme.dp(54f)).roundToInt()
        val inputBot = (inputTop + Theme.dp(44f)).roundToInt()
        editText.layout(
            (cx + pad).roundToInt(),
            inputTop,
            (cx + cardW - pad).roundToInt(),
            inputBot,
        )

        val btnH = Theme.dp(36f)
        val btnTop = cy + cardH - pad - btnH
        val btnW = (cardW - pad * 2f - Theme.dp(8f) * if (allowEmpty) 2 else 1) / if (allowEmpty) 3 else 2
        var bx = cx + pad
        cancelRect.set(bx, btnTop, bx + btnW, btnTop + btnH)
        bx += btnW + Theme.dp(8f)
        if (allowEmpty) {
            clearRect.set(bx, btnTop, bx + btnW, btnTop + btnH)
            bx += btnW + Theme.dp(8f)
        } else {
            clearRect.setEmpty()
        }
        okRect.set(bx, btnTop, bx + btnW, btnTop + btnH)
    }

    override fun onDraw(canvas: Canvas) {
        scrimPaint.color = 0xBB000000.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)

        cardPaint.color = Theme.bg
        cardPaint.style = Paint.Style.FILL
        canvas.drawRect(cardRect, cardPaint)
        cardPaint.color = Theme.fg
        DrawKit.drawCrispBorder(canvas, cardRect.left, cardRect.top, cardRect.right, cardRect.bottom, Theme.borderPx, cardPaint)

        Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
        canvas.drawText(title, cardRect.left + Theme.cardPad, cardRect.top + Theme.dp(32f), textPaint)

        // Input box border
        DrawKit.drawCrispBorder(
            canvas,
            editText.left.toFloat(),
            editText.top.toFloat(),
            editText.right.toFloat(),
            editText.bottom.toFloat(),
            Theme.borderPx,
            cardPaint,
        )

        drawButton(canvas, cancelRect, "CANCEL", false)
        if (!clearRect.isEmpty) drawButton(canvas, clearRect, "CLEAR", false)
        drawButton(canvas, okRect, "SAVE", true)
    }

    private fun drawButton(canvas: Canvas, rect: RectF, label: String, filled: Boolean) {
        if (filled) {
            canvas.drawRect(rect, Theme.fillPaint)
            Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.ink)
        } else {
            cardPaint.color = Theme.fg
            DrawKit.drawCrispBorder(canvas, rect.left, rect.top, rect.right, rect.bottom, Theme.borderPx, cardPaint)
            Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.fg)
        }
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        val base = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
        Fonts.drawPixelText(canvas, label, rect.centerX(), base, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            when {
                okRect.contains(x, y) -> {
                    hideIme()
                    onConfirm(editText.text?.toString()?.trim().orEmpty())
                }
                !clearRect.isEmpty && clearRect.contains(x, y) -> {
                    hideIme()
                    onConfirm("")
                }
                cancelRect.contains(x, y) || !cardRect.contains(x, y) -> {
                    hideIme()
                    onCancel()
                }
            }
        }
        return true
    }

    private fun hideIme() {
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(editText.windowToken, 0)
    }
}

/**
 * Retro bordered action list overlay for long-press menus.
 */
class RetroActionOverlay(
    context: Context,
    private val title: String,
    private val items: List<Pair<String, () -> Unit>>,
    private val onDismiss: () -> Unit,
) : View(context) {
    private val paint = Paint()
    private val textPaint = Paint()
    private val cardRect = RectF()
    private val itemRects = ArrayList<RectF>()

    init {
        isClickable = true
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val w = (right - left).toFloat()
        val h = (bottom - top).toFloat()
        val cardW = w - Theme.screenMarginH * 2f
        val rowH = Theme.rowHeight
        val headerH = Theme.dp(46f)
        val cardH = headerH + items.size * rowH + Theme.dp(8f)
        val cx = Theme.screenMarginH
        val cy = (h - cardH) * 0.5f
        cardRect.set(cx, cy, cx + cardW, cy + cardH)
        itemRects.clear()
        var ry = cy + headerH
        for (i in items.indices) {
            itemRects.add(RectF(cx, ry, cx + cardW, ry + rowH))
            ry += rowH
        }
    }

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = 0xBB000000.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        paint.color = Theme.bg
        canvas.drawRect(cardRect, paint)
        paint.color = Theme.fg
        DrawKit.drawCrispBorder(canvas, cardRect.left, cardRect.top, cardRect.right, cardRect.bottom, Theme.borderPx, paint)

        Fonts.applyPixel(textPaint, Theme.sectionLabelTextPx, Theme.dim, 0.15f)
        canvas.drawText(title.uppercase(), cardRect.left + Theme.cardPad, cardRect.top + Theme.dp(28f), textPaint)

        Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
        val fm = textPaint.fontMetrics
        for (i in items.indices) {
            val r = itemRects[i]
            val base = r.centerY() - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(items[i].first, r.left + Theme.cardPad, base, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            for (i in itemRects.indices) {
                if (itemRects[i].contains(x, y)) {
                    onDismiss()
                    items[i].second.invoke()
                    return true
                }
            }
            onDismiss()
        }
        return true
    }
}

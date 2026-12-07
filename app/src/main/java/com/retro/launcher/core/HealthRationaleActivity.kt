package com.retro.launcher.core

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.health.connect.HealthConnectManager
import com.retro.launcher.ui.DrawKit
import kotlin.math.roundToInt

/**
 * Displays Health Connect permission rationale when opened from the system Health Connect UI.
 */
class HealthRationaleActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Fonts.init(this)
        val prefs = Prefs(this)
        Theme.initMetrics(this)
        Theme.apply(prefs)
        setContentView(RationaleView(this))
    }

    private inner class RationaleView(context: android.content.Context) : View(context) {
        private val textPaint = TextPaint()
        private val cardRect = RectF()
        private val okRect = RectF()
        private val settingsRect = RectF()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            canvas.drawRect(0f, 0f, w, h, Theme.bgPaint)

            val margin = Theme.screenMarginH
            val pad = Theme.cardPad
            val top = (h * 0.24f).roundToInt().toFloat()
            val cardW = w - margin * 2f

            Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.fg)
            val body = "GDRetro reads Steps, Calories Burned, and Sleep locally from Health Connect solely to display your daily stats on the Home and Insights screens. No health data leaves your device."
            val layout = StaticLayout.Builder
                .obtain(body, 0, body.length, textPaint, (cardW - pad * 2f).roundToInt().coerceAtLeast(10))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(Theme.dp(3f), 1f)
                .build()

            val btnH = Theme.dp(38f)
            val titleY = top + pad + Theme.dp(16f)
            val bodyY = titleY + Theme.dp(18f)
            val btnTop = bodyY + layout.height + Theme.dp(20f)
            val cardBot = btnTop + btnH + pad
            cardRect.set(margin, top, w - margin, cardBot)

            DrawKit.drawCrispBorder(canvas, cardRect.left, cardRect.top, cardRect.right, cardRect.bottom, Theme.borderPx, Theme.fgStrokePaint)

            Fonts.applyPixel(textPaint, Theme.sectionLabelTextPx, Theme.fg, 0.12f)
            Fonts.drawPixelText(canvas, "GDRETRO HEALTH ACCESS", margin + pad, titleY, textPaint)

            canvas.save()
            canvas.translate(margin + pad, bodyY)
            layout.draw(canvas)
            canvas.restore()

            val halfW = (cardW - pad * 2f - Theme.dp(10f)) * 0.5f
            settingsRect.set(margin + pad, btnTop, margin + pad + halfW, btnTop + btnH)
            okRect.set(settingsRect.right + Theme.dp(10f), btnTop, w - margin - pad, btnTop + btnH)

            DrawKit.drawCrispBorder(canvas, settingsRect.left, settingsRect.top, settingsRect.right, settingsRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
            drawCenteredPixel(canvas, settingsRect, "PERMISSIONS", Theme.fg)

            canvas.drawRect(okRect, Theme.fillPaint)
            drawCenteredPixel(canvas, okRect, "CLOSE", Theme.ink)
        }

        private fun drawCenteredPixel(canvas: Canvas, r: RectF, text: String, color: Int) {
            Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, color)
            textPaint.textAlign = Paint.Align.CENTER
            val fm = textPaint.fontMetrics
            val base = r.centerY() - (fm.ascent + fm.descent) * 0.5f
            Fonts.drawPixelText(canvas, text, r.centerX(), base, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                val x = event.x
                val y = event.y
                if (settingsRect.contains(x, y)) {
                    try {
                        startActivity(
                            Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS)
                                .putExtra(Intent.EXTRA_PACKAGE_NAME, packageName),
                        )
                    } catch (_: Exception) {
                    }
                    return true
                }
                if (okRect.contains(x, y)) {
                    finish()
                    return true
                }
            }
            return true
        }
    }
}

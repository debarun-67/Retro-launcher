package com.retro.launcher.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Icons
import com.retro.launcher.core.Theme
import com.retro.launcher.data.MediaState
import com.retro.launcher.ui.DrawKit
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Expanded Retro Dynamic Island card overlay shown when tapping the Dynamic Island pill.
 * Compact cassette/winamp-style layout in the active theme palette:
 * top-left dark visualizer screen (or monochrome cover art), top-right title/artist/time,
 * middle scrub slider, and bottom 5-button retro control bar.
 */
class RetroMediaOverlay(
    context: Context,
    private val topInset: Int,
    private val mediaState: MediaState,
    private val onDismiss: () -> Unit,
) : View(context) {

    private val cardRect = RectF()
    private val shadowRect = RectF()
    private val screenRect = RectF()
    private val infoRect = RectF()
    private val progressRect = RectF()
    private val progressHitRect = RectF()
    private val thumbRect = RectF()

    private val prevRect = RectF()
    private val playRect = RectF()
    private val nextRect = RectF()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = TextPaint()
    private val path = Path()

    private var cachedArtSrc: Bitmap? = null
    private var cachedMonoArt: Bitmap? = null
    private var showCoverMode = false
    private var draggingSeek = false
    private var scrubRatio = -1f
    private var animPhase = 0

    // Base levels (1..9 segments out of 9) sculpted like classic stereo equalizer envelope
    private val eqBaseLevels = intArrayOf(2, 6, 9, 6, 3, 2, 4, 3, 6, 4, 3, 7, 2)

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            if (mediaState.active && mediaState.playing) {
                animPhase = (animPhase + 1) and 0xFF
                invalidate()
                postDelayed(this, 220L)
            }
        }
    }

    init {
        isClickable = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(tickRunnable)
        if (mediaState.playing) {
            postDelayed(tickRunnable, 220L)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tickRunnable)
        super.onDetachedFromWindow()
    }

    private fun resolveMonoArt(artSz: Int): Bitmap? {
        val raw = mediaState.artBitmap ?: return null
        if (raw !== cachedArtSrc || cachedMonoArt == null) {
            cachedArtSrc = raw
            cachedMonoArt = MonochromeLogos.toMonochromeArt(raw, artSz)
        }
        return cachedMonoArt
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Scrim
        paint.style = Paint.Style.FILL
        paint.color = 0xAA000000.toInt()
        canvas.drawRect(0f, 0f, w, h, paint)

        val margin = Theme.homeMarginH
        val pad = Theme.dp(14f)
        val top = topInset + Theme.dp(10f)
        val screenH = Theme.dp(74f)
        val cardH = pad * 2f + screenH + Theme.dp(24f) + Theme.dp(36f) + Theme.dp(6f)
        val radius = Theme.dp(8f)
        val shadowOffset = Theme.dp(4f)

        cardRect.set(margin, top, w - margin, top + cardH)
        shadowRect.set(
            cardRect.left + shadowOffset,
            cardRect.top + shadowOffset,
            cardRect.right + shadowOffset,
            cardRect.bottom + shadowOffset,
        )

        // Retro hard offset shadow
        paint.style = Paint.Style.FILL
        paint.color = Theme.ink
        canvas.drawRoundRect(shadowRect, radius, radius, paint)

        // Main card surface + crisp outline in active theme
        paint.color = Theme.bg
        canvas.drawRoundRect(cardRect, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.borderPx
        paint.color = Theme.fg
        canvas.drawRoundRect(cardRect, radius, radius, paint)
        paint.style = Paint.Style.FILL

        val innerL = cardRect.left + pad
        val innerR = cardRect.right - pad
        val innerW = innerR - innerL

        // 1. Top-left dark display screen + Top-right Track / Artist / Timestamp
        val screenW = innerW * 0.48f
        val screenT = cardRect.top + pad
        screenRect.set(innerL, screenT, innerL + screenW, screenT + screenH)

        val screenRadius = Theme.dp(5f)
        paint.style = Paint.Style.FILL
        paint.color = if (Theme.isLight) Theme.fg else Theme.ink
        canvas.drawRoundRect(screenRect, screenRadius, screenRadius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.borderPx * 0.9f
        paint.color = Theme.fg
        canvas.drawRoundRect(screenRect, screenRadius, screenRadius, paint)
        paint.style = Paint.Style.FILL

        if (showCoverMode) {
            drawCoverInsideScreen(canvas, screenRect)
        } else {
            drawEqualizerInsideScreen(canvas, screenRect)
        }

        // Right column: Song title, Artist name, elapsed / duration
        val infoL = screenRect.right + Theme.dp(14f)
        val infoMaxW = (innerR - infoL).coerceAtLeast(16f)
        infoRect.set(infoL, screenT, innerR, screenT + screenH)

        val rawTitle = mediaState.title.ifEmpty { "Nothing Playing" }.uppercase(java.util.Locale.US)
        Fonts.applyPixel(textPaint, Theme.dp(11.5f), Theme.fg, 0.06f)
        val ellTitle = TextUtils.ellipsize(rawTitle, textPaint, infoMaxW, TextUtils.TruncateAt.END).toString()
        Fonts.drawPixelText(canvas, ellTitle, infoL, screenT + Theme.dp(20f), textPaint)

        val rawArtist = mediaState.artist.ifEmpty { mediaState.sourceLabel.ifEmpty { "Unknown Artist" } }.uppercase(java.util.Locale.US)
        Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.dim, 0.08f)
        val ellArtist = TextUtils.ellipsize(rawArtist, textPaint, infoMaxW, TextUtils.TruncateAt.END).toString()
        Fonts.drawPixelText(canvas, ellArtist, infoL, screenT + Theme.dp(39f), textPaint)

        val dur = mediaState.durationMs
        val pos = if (draggingSeek && scrubRatio >= 0f && dur > 0L) (dur * scrubRatio).toLong() else mediaState.currentPositionMs()
        val timeText = if (dur > 0L) "${formatMmSs(pos)} / ${formatMmSs(dur)}" else if (mediaState.playing) "LIVE" else "PAUSED"
        Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.fg, 0.06f)
        Fonts.drawPixelText(canvas, timeText, infoL, screenT + Theme.dp(62f), textPaint)

        // 2. Middle Scrub Slider Track + Thumb
        val sliderCy = screenRect.bottom + Theme.dp(17f)
        val trackH = Theme.dp(5f)
        val pTop = sliderCy - trackH * 0.5f
        progressRect.set(innerL, pTop, innerR, pTop + trackH)
        progressHitRect.set(innerL, sliderCy - Theme.dp(14f), innerR, sliderCy + Theme.dp(14f))

        val ratio = when {
            draggingSeek && scrubRatio >= 0f -> scrubRatio
            dur > 0L -> (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            else -> if (mediaState.playing) 0.45f else 0f
        }

        val trackR = trackH * 0.5f
        paint.style = Paint.Style.FILL
        paint.color = Theme.dim
        paint.alpha = 45
        canvas.drawRoundRect(progressRect, trackR, trackR, paint)
        paint.alpha = 255

        val fillRight = (progressRect.left + progressRect.width() * ratio).coerceIn(progressRect.left, progressRect.right)
        if (fillRight > progressRect.left + 1f) {
            paint.color = Theme.fillBase
            canvas.drawRoundRect(RectF(progressRect.left, progressRect.top, fillRight, progressRect.bottom), trackR, trackR, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.borderPx * 0.8f
        paint.color = Theme.fg
        canvas.drawRoundRect(progressRect, trackR, trackR, paint)

        val thumbW = Theme.dp(10f)
        val thumbH = Theme.dp(13f)
        val thumbCx = fillRight.coerceIn(progressRect.left + thumbW * 0.5f, progressRect.right - thumbW * 0.5f)
        thumbRect.set(thumbCx - thumbW * 0.5f, sliderCy - thumbH * 0.5f, thumbCx + thumbW * 0.5f, sliderCy + thumbH * 0.5f)
        paint.style = Paint.Style.FILL
        paint.color = Theme.bg
        canvas.drawRoundRect(thumbRect, Theme.dp(2f), Theme.dp(2f), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.borderPx * 0.9f
        paint.color = Theme.fg
        canvas.drawRoundRect(thumbRect, Theme.dp(2f), Theme.dp(2f), paint)
        paint.style = Paint.Style.FILL

        // 3. Bottom centered 3-button retro control bar: |<   [ || / ▶ ]   >|
        val ctrlTop = sliderCy + Theme.dp(15f)
        val btnH = Theme.dp(34f)
        val centerBtnW = Theme.dp(54f)
        val smallRadius = Theme.dp(4f)

        val centerCx = cardRect.centerX()
        playRect.set(centerCx - centerBtnW * 0.5f, ctrlTop, centerCx + centerBtnW * 0.5f, ctrlTop + btnH)
        val arrowGap = Theme.dp(18f)
        val arrowHitW = Theme.dp(40f)
        prevRect.set(playRect.left - arrowGap - arrowHitW, ctrlTop, playRect.left - arrowGap, ctrlTop + btnH)
        nextRect.set(playRect.right + arrowGap, ctrlTop, playRect.right + arrowGap + arrowHitW, ctrlTop + btnH)

        // Prev |<
        drawTransportGlyph(canvas, prevRect.centerX(), prevRect.centerY(), Theme.dp(12f), kind = -1, color = Theme.fg)

        // Center filled Play/Pause button
        paint.style = Paint.Style.FILL
        paint.color = Theme.fillBase
        canvas.drawRoundRect(playRect, smallRadius, smallRadius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.borderPx * 0.9f
        paint.color = Theme.fg
        canvas.drawRoundRect(playRect, smallRadius, smallRadius, paint)
        drawCenterPlayPauseGlyph(canvas, playRect.centerX(), playRect.centerY(), mediaState.playing, Theme.ink)

        // Next >|
        drawTransportGlyph(canvas, nextRect.centerX(), nextRect.centerY(), Theme.dp(12f), kind = 1, color = Theme.fg)
        paint.style = Paint.Style.FILL
    }

    private fun drawEqualizerInsideScreen(canvas: Canvas, sr: RectF) {
        val padH = Theme.dp(9f)
        val padV = Theme.dp(9f)
        val cols = eqBaseLevels.size
        val maxSegs = 9
        val areaW = sr.width() - padH * 2f
        val areaH = sr.height() - padV * 2f
        val colGap = Theme.dp(2f)
        val segW = (areaW - colGap * (cols - 1)) / cols
        val rowGap = Theme.dp(1.6f)
        val segH = (areaH - rowGap * (maxSegs - 1)) / maxSegs

        paint.style = Paint.Style.FILL
        paint.color = if (Theme.isLight) Theme.bg else Theme.fg
        val baseBot = sr.bottom - padV

        for (c in 0 until cols) {
            val base = eqBaseLevels[c]
            val segs = if (mediaState.playing) {
                val wave = sin(animPhase * 0.7 + c * 1.15)
                (base + (wave * 2.2).roundToInt()).coerceIn(1, maxSegs)
            } else {
                base.coerceIn(1, maxSegs)
            }
            val sx0 = sr.left + padH + c * (segW + colGap)
            val sx1 = sx0 + segW
            for (r in 0 until segs) {
                val sy1 = baseBot - r * (segH + rowGap)
                val sy0 = sy1 - segH
                canvas.drawRect(sx0, sy0, sx1, sy1, paint)
            }
        }
    }

    private fun drawCoverInsideScreen(canvas: Canvas, sr: RectF) {
        val artSz = (sr.height() - Theme.dp(10f)).roundToInt().coerceAtLeast(24)
        val monoArt = resolveMonoArt(artSz)
        val left = sr.centerX() - artSz * 0.5f
        val top = sr.centerY() - artSz * 0.5f
        if (monoArt != null) {
            canvas.drawBitmap(monoArt, left, top, bmpPaint)
            DrawKit.drawCrispBorder(canvas, left, top, left + artSz, top + artSz, Theme.dp(1f), Theme.fgStrokePaint)
        } else {
            val musicIcon = Icons.getBitmap("", mediaState.title, "music", artSz - 8)
            canvas.drawBitmap(musicIcon, left + 4f, top + 4f, bmpPaint)
        }
    }

    private fun drawCenterPlayPauseGlyph(canvas: Canvas, cx: Float, cy: Float, playing: Boolean, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        if (playing) {
            val barW = Theme.dp(3f)
            val gap = Theme.dp(3.5f)
            val halfH = Theme.dp(6.5f)
            canvas.drawRect(cx - gap * 0.5f - barW, cy - halfH, cx - gap * 0.5f, cy + halfH, paint)
            canvas.drawRect(cx + gap * 0.5f, cy - halfH, cx + gap * 0.5f + barW, cy + halfH, paint)
        } else {
            val r = Theme.dp(7f)
            path.reset()
            path.moveTo(cx - r * 0.55f, cy - r * 0.85f)
            path.lineTo(cx + r * 0.85f, cy)
            path.lineTo(cx - r * 0.55f, cy + r * 0.85f)
            path.close()
            canvas.drawPath(path, paint)
        }
    }

    private fun drawTransportGlyph(canvas: Canvas, cx: Float, cy: Float, sz: Float, kind: Int, color: Int) {
        val half = sz * 0.5f
        val barW = Theme.dp(2f)
        paint.style = Paint.Style.FILL
        paint.color = color
        if (kind < 0) {
            canvas.drawRect(cx - half, cy - half * 0.85f, cx - half + barW, cy + half * 0.85f, paint)
            path.reset()
            path.moveTo(cx - half + barW + Theme.dp(1.2f), cy)
            path.lineTo(cx + half, cy - half * 0.85f)
            path.lineTo(cx + half, cy + half * 0.85f)
            path.close()
            canvas.drawPath(path, paint)
        } else {
            canvas.drawRect(cx + half - barW, cy - half * 0.85f, cx + half, cy + half * 0.85f, paint)
            path.reset()
            path.moveTo(cx + half - barW - Theme.dp(1.2f), cy)
            path.lineTo(cx - half, cy - half * 0.85f)
            path.lineTo(cx - half, cy + half * 0.85f)
            path.close()
            canvas.drawPath(path, paint)
        }
    }

    private fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format(java.util.Locale.US, "%02d:%02d", m, s)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (progressHitRect.contains(x, y) && mediaState.durationMs > 0L) {
                    draggingSeek = true
                    scrubRatio = ((x - progressRect.left) / progressRect.width()).coerceIn(0f, 1f)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (draggingSeek) {
                    scrubRatio = ((x - progressRect.left) / progressRect.width()).coerceIn(0f, 1f)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                draggingSeek = false
                scrubRatio = -1f
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (draggingSeek) {
                    val dur = mediaState.durationMs
                    if (dur > 0L && scrubRatio >= 0f) {
                        mediaState.seekTo((dur * scrubRatio).roundToInt().toLong())
                    }
                    draggingSeek = false
                    scrubRatio = -1f
                    invalidate()
                    return true
                }
                when {
                    !cardRect.contains(x, y) -> onDismiss()
                    prevRect.contains(x, y) -> {
                        mediaState.skipPrevious()
                        postDelayed({ invalidate() }, 120L)
                    }
                    playRect.contains(x, y) -> {
                        mediaState.togglePlayPause()
                        removeCallbacks(tickRunnable)
                        postDelayed({
                            invalidate()
                            if (mediaState.playing) postDelayed(tickRunnable, 220L)
                        }, 120L)
                    }
                    nextRect.contains(x, y) -> {
                        mediaState.skipNext()
                        postDelayed({ invalidate() }, 120L)
                    }
                    infoRect.contains(x, y) -> {
                        onDismiss()
                        mediaState.openPlayer()
                    }
                    screenRect.contains(x, y) -> {
                        showCoverMode = !showCoverMode
                        invalidate()
                    }
                }
                return true
            }
        }
        return true
    }
}

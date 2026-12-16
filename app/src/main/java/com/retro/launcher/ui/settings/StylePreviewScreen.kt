package com.retro.launcher.ui.settings

import com.retro.launcher.core.PersonalWallpaper
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.retro.launcher.core.BgExecutor
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.HomeStyleSpec
import com.retro.launcher.core.HomeStyles
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Full-screen interactive preview for a Home / Lock Screen style backdrop.
 * Allows toggling between a Home HUD mockup and a Lock Screen clock mockup,
 * adjusting backdrop visibility (SUBTLE / MEDIUM / BOLD), and applying the style
 * to the GDRetro Home screen, Android Lock Screen (WallpaperManager.FLAG_LOCK), or Both.
 */
class StylePreviewScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    private val style: HomeStyleSpec,
    private val photo: android.graphics.Bitmap? = null,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val fillPaint = Paint()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var topInset = 0
    private var bottomInset = 0

    private var previewStrength: Int = prefs.homeStyleStrength.coerceIn(0, 2)
    private var previewMode: Int = 0 // 0 = HOME mockup, 1 = LOCK mockup
    private var applyingWallpaper = false
    private var statusMessage: String? = null

    private val backRect = RectF()
    private val hitZones = ArrayList<Pair<RectF, () -> Unit>>()

    private var downX = 0f
    private var downY = 0f
    private var moved = false

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())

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

        // 1. Live full-screen backdrop preview using active Theme palette.
        HomeStyles.drawPreviewBackdrop(canvas, style.id, w, h, previewStrength, photo)

        // 2. Top bar with back chevron + style name and HOME | LOCK preview switcher.
        val hdrBottom = DrawKit.drawHeader(
            canvas,
            w,
            topInset,
            style.label,
            true,
            textPaint,
            iconPaint,
            backRect,
        )
        hitZones.add(RectF(backRect) to { host.pop() })

        val margin = Theme.screenMarginH
        val switchW = Theme.dp(118f)
        val switchH = Theme.dp(28f)
        val switchR = w - margin
        val switchL = switchR - switchW
        val hdrCy = topInset.toFloat() + Theme.dp(8f) + Theme.dp(46f) * 0.5f
        val switchT = hdrCy - switchH * 0.5f
        val switchB = hdrCy + switchH * 0.5f

        fillPaint.style = Paint.Style.FILL
        fillPaint.color = Theme.bg
        canvas.drawRect(switchL, switchT, switchR, switchB, fillPaint)
        DrawKit.drawCrispBorder(canvas, switchL, switchT, switchR, switchB, Theme.borderPx, Theme.fgStrokePaint)

        val modeLabels = listOf("HOME", "LOCK")
        val segW = switchW / 2f
        for (i in 0..1) {
            val sl = switchL + i * segW
            val sr = sl + segW
            val active = previewMode == i
            if (active) {
                fillPaint.color = Theme.fg
                canvas.drawRect(sl, switchT, sr, switchB, fillPaint)
            } else if (i > 0) {
                canvas.drawLine(sl, switchT, sl, switchB, Theme.fgStrokePaint)
            }
            Fonts.applyPixel(textPaint, Theme.sp(10f), if (active) Theme.bg else Theme.fg, 0.08f)
            val tw = textPaint.measureText(modeLabels[i])
            val fm = textPaint.fontMetrics
            val by = hdrCy - (fm.ascent + fm.descent) * 0.5f
            Fonts.drawPixelText(canvas, modeLabels[i], sl + (segW - tw) * 0.5f, by, textPaint)
            hitZones.add(RectF(sl, switchT - Theme.dp(6f), sr, switchB + Theme.dp(6f)) to {
                if (previewMode != i) {
                    previewMode = i
                    invalidate()
                }
            })
        }

        // 3. Bottom floating control card geometry (measured first so mockup stays clear of it).
        val pad = Theme.dp(14f)
        val dockL = margin
        val dockR = w - margin
        val dockW = dockR - dockL
        val visH = Theme.dp(30f)
        val btnH = Theme.dp(36f)
        val dockH = pad * 2f + Theme.dp(38f) + visH + Theme.dp(10f) + btnH + Theme.dp(10f)
        val dockB = h - bottomInset - Theme.dp(14f)
        val dockT = dockB - dockH

        // 4. Mockup HUD preview between hdrBottom and dockT so contrast is obvious.
        val now = Date()
        val nowTime = timeFmt.format(now)
        val nowDate = dateFmt.format(now).uppercase(Locale.getDefault())
        if (previewMode == 0) {
            drawHomeMockup(canvas, w, hdrBottom, dockT, nowTime, nowDate)
        } else {
            drawLockMockup(canvas, w, hdrBottom, dockT, nowTime, nowDate)
        }

        // 5. Floating retro action dock (solid Theme.bg + crisp border).
        fillPaint.color = Theme.bg
        canvas.drawRect(dockL, dockT, dockR, dockB, fillPaint)
        DrawKit.drawCrispBorder(canvas, dockL, dockT, dockR, dockB, Theme.borderPx, Theme.fgStrokePaint)

        val innerL = dockL + pad
        val innerR = dockR - pad
        val innerW = innerR - innerL
        var cy = dockT + pad

        // Style caption + status badge.
        Fonts.applyMono(textPaint, Theme.sp(13f), Theme.fg)
        val titleFm = textPaint.fontMetrics
        canvas.drawText(style.note, innerL, cy - titleFm.ascent, textPaint)

        val badge = statusMessage ?: if ((photo == null || photo === PersonalWallpaper.active) && prefs.homeStyleId == style.id) "ACTIVE ON HOME" else "PREVIEW"
        Fonts.applyPixel(textPaint, Theme.sp(10f), Theme.dim, 0.1f)
        val badgeW = textPaint.measureText(badge)
        val badgeFm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, badge, innerR - badgeW, cy - badgeFm.ascent, textPaint)
        cy += Theme.dp(24f)

        // Visibility strength bar (SUBTLE | MEDIUM | BOLD).
        val visLabels = listOf("SUBTLE", "MEDIUM", "BOLD")
        val visTop = cy
        val visBot = visTop + visH
        DrawKit.drawCrispBorder(canvas, innerL, visTop, innerR, visBot, Theme.borderPx, Theme.fgStrokePaint)
        val visSegW = innerW / 3f
        for (i in 0 until 3) {
            val sl = innerL + i * visSegW
            val sr = sl + visSegW
            val selected = previewStrength == i
            if (selected) {
                fillPaint.color = Theme.fg
                canvas.drawRect(sl, visTop, sr, visBot, fillPaint)
            } else if (i > 0) {
                canvas.drawLine(sl, visTop, sl, visBot, Theme.fgStrokePaint)
            }
            Fonts.applyPixel(textPaint, Theme.sp(10.5f), if (selected) Theme.bg else Theme.fg, 0.08f)
            val lw = textPaint.measureText(visLabels[i])
            val lfm = textPaint.fontMetrics
            val by = (visTop + visBot) * 0.5f - (lfm.ascent + lfm.descent) * 0.5f
            Fonts.drawPixelText(canvas, visLabels[i], sl + (visSegW - lw) * 0.5f, by, textPaint)
            hitZones.add(RectF(sl, visTop - Theme.dp(4f), sr, visBot + Theme.dp(4f)) to {
                if (previewStrength != i) {
                    previewStrength = i
                    statusMessage = null
                    invalidate()
                }
            })
        }
        cy = visBot + Theme.dp(10f)

        // 3 Action buttons: HOME | LOCK SCREEN | BOTH.
        val gap = Theme.dp(8f)
        val availW = innerW - gap * 2f
        val homeW = availW * 0.28f
        val lockW = availW * 0.44f
        val bothW = availW * 0.28f

        val isHomeActive = (photo == null || photo === PersonalWallpaper.active) && prefs.homeStyleId == style.id && prefs.homeStyleStrength == previewStrength
        drawActionButton(
            canvas,
            RectF(innerL, cy, innerL + homeW, cy + btnH),
            if (applyingWallpaper) "..." else "HOME",
            filled = isHomeActive,
            action = ::applyToHomeOnly,
        )
        drawActionButton(
            canvas,
            RectF(innerL + homeW + gap, cy, innerL + homeW + gap + lockW, cy + btnH),
            if (applyingWallpaper) "APPLYING..." else "LOCK SCREEN",
            filled = false,
            action = ::applyToLockOnly,
        )
        drawActionButton(
            canvas,
            RectF(innerL + homeW + gap + lockW + gap, cy, innerR, cy + btnH),
            if (applyingWallpaper) "..." else "BOTH",
            filled = false,
            action = ::applyToBoth,
        )
    }

    private fun drawHomeMockup(
        canvas: Canvas,
        w: Float,
        hdrBottom: Float,
        dockT: Float,
        nowTime: String,
        nowDate: String,
    ) {
        val margin = Theme.screenMarginH
        val topY = hdrBottom + Theme.dp(18f)
        if (topY + Theme.dp(90f) > dockT) return

        // Top home date/time mockup row.
        Fonts.applyMono(textPaint, Theme.sp(28f), Theme.fg)
        val tfm = textPaint.fontMetrics
        canvas.drawText(nowTime, margin, topY - tfm.ascent, textPaint)

        Fonts.applyPixel(textPaint, Theme.sp(11f), Theme.dim, 0.14f)
        val dfm = textPaint.fontMetrics
        val subY = topY - tfm.ascent + tfm.descent + Theme.dp(2f) - dfm.ascent
        Fonts.drawPixelText(canvas, nowDate, margin, subY, textPaint)

        val ruleY = subY + dfm.descent + Theme.dp(12f)
        DrawKit.drawDottedHLine(canvas, margin, w - margin, ruleY, Theme.dottedStep, Theme.dimPaint)

        // Small preview app row hint.
        Fonts.applyMono(textPaint, Theme.sp(15f), Theme.fg)
        val afm = textPaint.fontMetrics
        var ay = ruleY + Theme.dp(18f) - afm.ascent
        for (sample in listOf("Messages", "Phone", "Camera")) {
            if (ay + Theme.dp(20f) < dockT) {
                canvas.drawText(sample, margin, ay, textPaint)
                ay += Theme.dp(28f)
            }
        }
    }

    private fun drawLockMockup(
        canvas: Canvas,
        w: Float,
        hdrBottom: Float,
        dockT: Float,
        nowTime: String,
        nowDate: String,
    ) {
        val cx = w * 0.5f
        val availH = dockT - hdrBottom
        if (availH < Theme.dp(120f)) return

        // Minimal padlock glyph above date & time.
        val lockY = hdrBottom + Theme.dp(28f)
        val bodyW = Theme.dp(12f)
        val bodyH = Theme.dp(9f)
        val stroke = Theme.borderPx
        iconPaint.style = Paint.Style.STROKE
        iconPaint.strokeWidth = stroke
        iconPaint.color = Theme.dim
        iconPaint.isAntiAlias = true
        canvas.drawArc(
            cx - bodyW * 0.34f,
            lockY - bodyW * 0.42f,
            cx + bodyW * 0.34f,
            lockY + bodyW * 0.26f,
            180f,
            180f,
            false,
            iconPaint,
        )
        iconPaint.style = Paint.Style.FILL
        canvas.drawRect(cx - bodyW * 0.5f, lockY, cx + bodyW * 0.5f, lockY + bodyH, iconPaint)

        Fonts.applyPixel(textPaint, Theme.sp(12f), Theme.dim, 0.14f)
        val dw = textPaint.measureText(nowDate)
        val dfm = textPaint.fontMetrics
        val dateBase = lockY + bodyH + Theme.dp(18f) - dfm.ascent
        Fonts.drawPixelText(canvas, nowDate, cx - dw * 0.5f, dateBase, textPaint)

        Fonts.applyPixel(textPaint, Theme.sp(52f), Theme.fg, 0.04f)
        val tw = textPaint.measureText(nowTime)
        val tfm = textPaint.fontMetrics
        val timeBase = dateBase + dfm.descent + Theme.dp(8f) - tfm.ascent
        if (timeBase + tfm.descent < dockT - Theme.dp(16f)) {
            Fonts.drawPixelText(canvas, nowTime, cx - tw * 0.5f, timeBase, textPaint)
        }
    }

    private fun drawActionButton(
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

    private fun saveHomeSelection(strength: Int) {
        prefs.rememberLook()
        prefs.homeStyleId = style.id
        prefs.homeStyleStrength = strength
        HomeStyles.clearCache()
        host.applyThemeAndRefresh()
    }

    private fun applyToHomeOnly() {
        if (applyingWallpaper) return
        applySystemWallpaper(
            whichFlags = WallpaperManager.FLAG_SYSTEM,
            successLabel = "HOME WALLPAPER UPDATED",
        )
    }

    private fun applyToLockOnly() {
        if (applyingWallpaper) return
        applySystemWallpaper(
            whichFlags = WallpaperManager.FLAG_LOCK,
            successLabel = "LOCK SCREEN UPDATED",
        )
    }

    private fun applyToBoth() {
        if (applyingWallpaper) return
        applySystemWallpaper(
            whichFlags = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
            successLabel = "HOME + LOCK UPDATED",
        )
    }

    private fun applySystemWallpaper(whichFlags: Int, successLabel: String) {
        applyingWallpaper = true
        statusMessage = "SETTING WALLPAPER..."
        invalidate()

        val dm = resources.displayMetrics
        val targetW = if (width > 0) width else dm.widthPixels
        val targetH = if (height > 0) height else dm.heightPixels
        val chosenStrength = previewStrength
        val appCtx = context.applicationContext

        if (whichFlags and WallpaperManager.FLAG_SYSTEM != 0) {
            if (photo != null && photo !== PersonalWallpaper.active) {
                PersonalWallpaper.save(appCtx, photo) { saved ->
                    if (saved) {
                        saveHomeSelection(chosenStrength)
                        setWallpaper(whichFlags, successLabel, targetW, targetH, chosenStrength)
                    } else {
                        applyingWallpaper = false
                        statusMessage = "COULD NOT SAVE PHOTO"
                        invalidate()
                    }
                }
                return
            }
            saveHomeSelection(chosenStrength)
        }
        setWallpaper(whichFlags, successLabel, targetW, targetH, chosenStrength)
    }

    private fun setWallpaper(whichFlags: Int, successLabel: String, targetW: Int, targetH: Int, chosenStrength: Int) {
        val appCtx = context.applicationContext
        val chosenStyleId = style.id
        BgExecutor.execute {
            val resultMsg = try {
                val wm = WallpaperManager.getInstance(appCtx)
                if (!wm.isWallpaperSupported || !wm.isSetWallpaperAllowed) {
                    "WALLPAPER RESTRICTED"
                } else {
                    val bmp = HomeStyles.renderWallpaperBitmap(chosenStyleId, targetW, targetH, chosenStrength, photo)
                    val id = try {
                        wm.setBitmap(bmp, null, true, whichFlags)
                    } finally {
                        bmp.recycle()
                    }
                    if (id == 0) "WALLPAPER FAILED" else successLabel
                }
            } catch (_: Exception) {
                "WALLPAPER FAILED"
            }

            BgExecutor.postMain {
                applyingWallpaper = false
                statusMessage = resultMsg
                invalidate()
            }
        }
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

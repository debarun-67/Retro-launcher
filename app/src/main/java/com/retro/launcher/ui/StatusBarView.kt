package com.retro.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.view.MotionEvent
import android.view.View
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Theme
import com.retro.launcher.data.StatusInfo
import kotlin.math.max
import kotlin.math.min

/**
 * Clean retro status bar drawn in the top cutout band when "Notification bar" is HIDDEN.
 *
 * Left of camera: notification dots.
 * Right of camera (from extreme right moving left):
 *   battery (level fill + pct + charging bolt) <- SIM 1 & SIM 2 signals <- Wi-Fi <- other (BT, DND/Silent/Vibrate, Alarm, VPN, Camera/Mic active).
 */
class StatusBarView(
    context: Context,
    private val host: LauncherHost,
    private val statusInfo: StatusInfo,
) : View(context) {

    private val paint = Paint().apply { isAntiAlias = true }
    private val textPaint = Paint().apply { isAntiAlias = true }
    private val strokePaint = Paint().apply {
        style = Paint.Style.STROKE
        isAntiAlias = true
    }
    private val boltPath = Path()
    private val tmpRect = RectF()
    private val wifiArcRect = RectF()

    private var cutoutLeft = 0f
    private var cutoutRight = 0f
    private var barHeight = 0f
    private var isPagerActive = false

    private val leftHitRect = RectF()
    private val rightHitRect = RectF()

    fun updateCutout(leftPx: Int, rightPx: Int, heightPx: Int) {
        cutoutLeft = leftPx.toFloat()
        cutoutRight = rightPx.toFloat()
        barHeight = heightPx.toFloat()
        invalidate()
    }

    fun setPagerMode(pager: Boolean) {
        if (isPagerActive != pager) {
            isPagerActive = pager
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val fgColor = if (isPagerActive) Theme.dim else Theme.fg
        val dimColor = if (isPagerActive) Theme.pagerFrameBorder else Theme.dim
        val bgColor = if (isPagerActive) Theme.pagerBg else Theme.bg

        val margin = Theme.homeMarginH
        val cL = if (cutoutLeft > 0f && cutoutRight > cutoutLeft) cutoutLeft else w * 0.47f
        val cR = if (cutoutRight > cutoutLeft) cutoutRight else w * 0.53f
        val cy = (if (barHeight > 0f) min(h, barHeight) else h) * 0.52f

        leftHitRect.set(0f, 0f, cL, h)
        rightHitRect.set(cR, 0f, w, h)

        // 1. Left of camera: notification dots
        drawNotificationDots(canvas, margin, cL - Theme.dp(8f), cy, fgColor, dimColor)

        // 2. Right of camera: anchored at extreme right (w - margin), moving leftward:
        //    Battery <- SIM1 <- SIM2 <- Wi-Fi <- Gap / Other (BT, DND/Ringer, Alarm, VPN, Cam/Mic)
        val rightMin = cR + Theme.dp(4f)
        val rightEdge = w - margin
        if (rightEdge <= rightMin) return

        val pctStr = statusInfo.batteryPct.toString()
        val charging = statusInfo.batteryCharging

        Fonts.applyMono(textPaint, Theme.dp(9f), fgColor)
        val pctW = textPaint.measureText(pctStr)
        val boltSpace = if (charging) Theme.dp(6.5f) else 0f
        val batBodyW = max(Theme.dp(25.5f), pctW + boltSpace + Theme.dp(8f))
        val batNubW = Theme.dp(2f).coerceAtLeast(2f)
        val batTotalW = batBodyW + batNubW
        val batH = Theme.dp(14f)
        val iconH = batH

        val showSim1 = statusInfo.hasSimSignal || statusInfo.simNetworkLabel.isNotEmpty()
        val netText1 = statusInfo.simNetworkLabel
        Fonts.applyMono(textPaint, Theme.dp(10.5f), fgColor)
        val netLblW1 = if (netText1.isNotEmpty()) textPaint.measureText(netText1) + Theme.dp(2.5f) else 0f
        val barsW = Theme.dp(14.5f)
        val sim1TotalW = if (showSim1) netLblW1 + barsW else 0f

        val showSim2 = statusInfo.hasSim2Signal
        val sim2TotalW = if (showSim2) Theme.dp(14f) else 0f

        val showWifi = statusInfo.wifiEnabled
        val wifiW = if (showWifi) Theme.dp(16f) else 0f

        val showBt = statusInfo.btEnabled
        val btW = if (showBt) (if (statusInfo.btConnected) Theme.dp(13f) else Theme.dp(10f)) else 0f

        val showDndOrRinger = statusInfo.dndActive || statusInfo.ringerMode != AudioManager.RINGER_MODE_NORMAL
        val ringerW = if (showDndOrRinger) Theme.dp(13.5f) else 0f

        val showAlarm = statusInfo.alarmSet
        val alarmW = if (showAlarm) Theme.dp(13.5f) else 0f

        val showVpn = statusInfo.vpnActive
        val vpnW = if (showVpn) Theme.dp(19f) else 0f

        val showPrivacy = statusInfo.cameraInUse || statusInfo.micInUse
        val privacyW = if (showPrivacy) Theme.dp(11f) else 0f

        val itemCount = 1 +
            (if (showSim1) 1 else 0) +
            (if (showSim2) 1 else 0) +
            (if (showWifi) 1 else 0) +
            (if (showBt) 1 else 0) +
            (if (showDndOrRinger) 1 else 0) +
            (if (showAlarm) 1 else 0) +
            (if (showVpn) 1 else 0) +
            (if (showPrivacy) 1 else 0)

        val fixedW = batTotalW + sim1TotalW + sim2TotalW + wifiW + btW + ringerW + alarmW + vpnW + privacyW
        val availW = rightEdge - rightMin
        val gap = if (itemCount > 1) {
            ((availW - fixedW) / (itemCount - 1)).coerceIn(Theme.dp(2.5f), Theme.dp(6f))
        } else 0f

        var rx = rightEdge

        // (1) Extreme right: Battery (bigger border + fill level + percentage + charging bolt)
        rx -= batTotalW
        drawBatteryPill(
            canvas,
            rx,
            cy,
            batBodyW,
            batNubW,
            batH,
            statusInfo.batteryPct,
            pctStr,
            charging,
            fgColor,
            bgColor,
        )
        rx -= gap

        // (2) Left of battery: SIM 1 (data SIM network + bars) & SIM 2 (bars if present)
        if (showSim1) {
            rx -= sim1TotalW
            if (netText1.isNotEmpty()) {
                Fonts.applyMono(textPaint, Theme.dp(10.5f), fgColor)
                val nFm = textPaint.fontMetrics
                val nBase = cy - (nFm.ascent + nFm.descent) * 0.5f
                canvas.drawText(netText1, rx, nBase, textPaint)
            }
            drawSignalBars(canvas, rx + netLblW1, cy, barsW, iconH, statusInfo.simSignalBars, fgColor, dimColor)
            rx -= if (showSim2) min(gap, Theme.dp(4f)) else gap
        }
        if (showSim2 && rx - sim2TotalW >= rightMin) {
            rx -= sim2TotalW
            drawSignalBars(canvas, rx, cy, sim2TotalW, iconH, statusInfo.sim2SignalBars, fgColor, dimColor)
            rx -= gap
        }

        // (3) Left of signal: Wi-Fi when on
        if (showWifi && rx - wifiW >= rightMin) {
            rx -= wifiW
            val activeBars = if (statusInfo.wifiConnected) statusInfo.wifiBars else 0
            drawWifiArcs(canvas, rx, cy, wifiW, iconH, activeBars, fgColor, dimColor)
            rx -= gap
        }

        // (4) Left of Wi-Fi (gap for other icons): BT, DND/Silent/Vibrate, Alarm, VPN, Camera/Mic active
        if (showBt && rx - btW >= rightMin) {
            rx -= btW
            drawBluetooth(canvas, rx, cy, btW, iconH, statusInfo.btConnected, fgColor, dimColor)
            rx -= gap
        }
        if (showDndOrRinger && rx - ringerW >= rightMin) {
            rx -= ringerW
            drawDndOrRinger(canvas, rx, cy, ringerW, statusInfo.dndActive, statusInfo.ringerMode, fgColor)
            rx -= gap
        }
        if (showAlarm && rx - alarmW >= rightMin) {
            rx -= alarmW
            drawAlarmClock(canvas, rx, cy, alarmW, fgColor)
            rx -= gap
        }
        if (showVpn && rx - vpnW >= rightMin) {
            rx -= vpnW
            Fonts.applyMono(textPaint, Theme.dp(9.5f), fgColor)
            val vFm = textPaint.fontMetrics
            val vBase = cy - (vFm.ascent + vFm.descent) * 0.5f
            canvas.drawText("VPN", rx, vBase, textPaint)
            rx -= gap
        }
        if (showPrivacy && rx - privacyW >= rightMin) {
            rx -= privacyW
            drawPrivacyIndicator(canvas, rx, cy, privacyW, statusInfo.cameraInUse, statusInfo.micInUse, fgColor, bgColor)
        }
    }

    private fun drawNotificationDots(
        canvas: Canvas,
        startX: Float,
        maxX: Float,
        cy: Float,
        fgColor: Int,
        dimColor: Int,
    ) {
        val count = statusInfo.notificationCount
        if (count <= 0) return

        val r = Theme.dp(2.6f)
        val step = r * 2f + Theme.dp(4.2f)
        val maxDots = (((maxX - startX) / step).toInt()).coerceIn(1, 6)
        val shown = min(count, maxDots)

        paint.style = Paint.Style.FILL
        paint.color = fgColor

        var cx = startX + r
        for (i in 0 until shown) {
            canvas.drawCircle(cx, cy, r, paint)
            cx += step
        }
        if (count > maxDots && cx + r <= maxX) {
            strokePaint.color = dimColor
            strokePaint.strokeWidth = Theme.dp(1.2f)
            strokePaint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
            canvas.drawLine(cx, cy - r, cx, cy + r, strokePaint)
        }
    }

    private fun drawBatteryPill(
        canvas: Canvas,
        x: Float,
        cy: Float,
        bodyW: Float,
        nubW: Float,
        h: Float,
        pct: Int,
        pctStr: String,
        charging: Boolean,
        fgColor: Int,
        bgColor: Int,
    ) {
        val l = x
        val r = x + bodyW
        val t = cy - h * 0.5f
        val b = cy + h * 0.5f
        val rad = Theme.dp(2.2f)
        val stroke = Theme.dp(1.5f)

        strokePaint.color = fgColor
        strokePaint.strokeWidth = stroke
        tmpRect.set(l + stroke * 0.5f, t + stroke * 0.5f, r - stroke * 0.5f, b - stroke * 0.5f)
        canvas.drawRoundRect(tmpRect, rad, rad, strokePaint)

        paint.style = Paint.Style.FILL
        paint.color = fgColor
        val nubT = t + h * 0.27f
        val nubB = b - h * 0.27f
        tmpRect.set(r, nubT, r + nubW, nubB)
        canvas.drawRoundRect(tmpRect, Theme.dp(0.8f), Theme.dp(0.8f), paint)

        val innerL = l + stroke
        val innerT = t + stroke
        val innerR = r - stroke
        val innerB = b - stroke
        val fillR = innerL + (innerR - innerL) * (pct.coerceIn(0, 100) / 100f)

        Fonts.applyMono(textPaint, Theme.dp(9f), fgColor)
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        val textBase = cy - (fm.ascent + fm.descent) * 0.5f
        val boltW = if (charging) Theme.dp(5f) else 0f
        val textCenterX = if (charging) (innerL + innerR) * 0.5f + boltW * 0.55f else (innerL + innerR) * 0.5f
        val boltCx = textCenterX - textPaint.measureText(pctStr) * 0.5f - boltW * 0.65f

        if (charging) {
            buildBoltPath(boltCx, cy, boltW, h * 0.56f)
        }

        if (fillR > innerL) {
            canvas.save()
            canvas.clipRect(innerL, innerT, fillR, innerB)
            paint.color = fgColor
            canvas.drawRect(innerL, innerT, fillR, innerB, paint)
            if (charging) {
                paint.color = bgColor
                canvas.drawPath(boltPath, paint)
            }
            textPaint.color = bgColor
            canvas.drawText(pctStr, textCenterX, textBase, textPaint)
            canvas.restore()
        }

        if (fillR < innerR) {
            canvas.save()
            canvas.clipRect(fillR, innerT, innerR, innerB)
            paint.color = bgColor
            canvas.drawRect(fillR, innerT, innerR, innerB, paint)
            if (charging) {
                paint.color = fgColor
                canvas.drawPath(boltPath, paint)
            }
            textPaint.color = fgColor
            canvas.drawText(pctStr, textCenterX, textBase, textPaint)
            canvas.restore()
        }

        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun buildBoltPath(cx: Float, cy: Float, w: Float, h: Float) {
        val hw = w * 0.5f
        val hh = h * 0.5f
        boltPath.reset()
        boltPath.moveTo(cx + hw * 0.25f, cy - hh)
        boltPath.lineTo(cx - hw, cy + hh * 0.1f)
        boltPath.lineTo(cx - hw * 0.05f, cy + hh * 0.1f)
        boltPath.lineTo(cx - hw * 0.25f, cy + hh)
        boltPath.lineTo(cx + hw, cy - hh * 0.1f)
        boltPath.lineTo(cx + hw * 0.05f, cy - hh * 0.1f)
        boltPath.close()
    }

    private fun drawSignalBars(
        canvas: Canvas,
        x: Float,
        cy: Float,
        w: Float,
        h: Float,
        level: Int,
        fgColor: Int,
        dimColor: Int,
    ) {
        val bars = 4
        val gap = Theme.dp(1.2f)
        val bw = (w - gap * (bars - 1)) / bars
        val bot = cy + h * 0.5f
        val rad = bw * 0.35f

        paint.style = Paint.Style.FILL
        var bx = x
        for (i in 0 until bars) {
            val bh = h * (0.32f + i * 0.225f)
            paint.color = if (i < level) fgColor else dimColor
            tmpRect.set(bx, bot - bh, bx + bw, bot)
            canvas.drawRoundRect(tmpRect, rad, rad, paint)
            bx += bw + gap
        }
    }

    private fun drawWifiArcs(
        canvas: Canvas,
        x: Float,
        cy: Float,
        w: Float,
        h: Float,
        level: Int,
        fgColor: Int,
        dimColor: Int,
    ) {
        val pivotX = x + w * 0.5f
        val pivotY = cy + h * 0.44f
        val dotR = Theme.dp(1.4f)
        val stroke = Theme.dp(1.5f)

        paint.style = Paint.Style.FILL
        paint.color = if (level >= 1) fgColor else dimColor
        canvas.drawCircle(pivotX, pivotY - dotR * 0.4f, dotR, paint)

        strokePaint.strokeWidth = stroke
        strokePaint.strokeCap = Paint.Cap.ROUND

        val radii = floatArrayOf(Theme.dp(4.3f), Theme.dp(7.4f), Theme.dp(10.5f))
        for (i in radii.indices) {
            val r = radii[i]
            strokePaint.color = if (level >= i + 2) fgColor else dimColor
            wifiArcRect.set(pivotX - r, pivotY - r, pivotX + r, pivotY + r)
            canvas.drawArc(wifiArcRect, -132f, 84f, false, strokePaint)
        }
    }

    private fun drawBluetooth(
        canvas: Canvas,
        x: Float,
        cy: Float,
        w: Float,
        h: Float,
        connected: Boolean,
        fgColor: Int,
        dimColor: Int,
    ) {
        val cx = x + w * 0.5f
        val top = cy - h * 0.5f
        val bot = cy + h * 0.5f
        val arm = Theme.dp(2.6f)
        val stroke = Theme.dp(1.25f)

        strokePaint.color = if (connected) fgColor else dimColor
        strokePaint.strokeWidth = stroke
        strokePaint.strokeCap = Paint.Cap.ROUND

        canvas.drawLine(cx, top, cx, bot, strokePaint)
        val qTop = top + h * 0.25f
        val qBot = bot - h * 0.25f
        canvas.drawLine(cx, top, cx + arm, qTop, strokePaint)
        canvas.drawLine(cx + arm, qTop, cx - arm, qBot, strokePaint)
        canvas.drawLine(cx, bot, cx + arm, qBot, strokePaint)
        canvas.drawLine(cx + arm, qBot, cx - arm, qTop, strokePaint)

        if (connected) {
            paint.style = Paint.Style.FILL
            paint.color = fgColor
            val dotR = Theme.dp(1.1f)
            canvas.drawCircle(x + dotR, cy, dotR, paint)
            canvas.drawCircle(x + w - dotR, cy, dotR, paint)
        }
    }

    private fun drawDndOrRinger(
        canvas: Canvas,
        x: Float,
        cy: Float,
        w: Float,
        dnd: Boolean,
        ringerMode: Int,
        fgColor: Int,
    ) {
        val cx = x + w * 0.5f
        val r = w * 0.42f
        strokePaint.color = fgColor
        strokePaint.strokeWidth = Theme.dp(1.2f)
        strokePaint.strokeCap = Paint.Cap.ROUND

        if (dnd) {
            canvas.drawCircle(cx, cy, r, strokePaint)
            canvas.drawLine(cx - r * 0.55f, cy, cx + r * 0.55f, cy, strokePaint)
        } else if (ringerMode == AudioManager.RINGER_MODE_SILENT) {
            // Muted circle with diagonal slash
            canvas.drawCircle(cx, cy, r * 0.85f, strokePaint)
            canvas.drawLine(cx - r, cy - r, cx + r, cy + r, strokePaint)
        } else {
            // Vibrate: phone rect + side waves
            val bw = w * 0.44f
            val bh = w * 0.72f
            tmpRect.set(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f)
            canvas.drawRoundRect(tmpRect, Theme.dp(0.8f), Theme.dp(0.8f), strokePaint)
            val wx = bw * 0.5f + Theme.dp(1.8f)
            canvas.drawLine(cx - wx, cy - bh * 0.3f, cx - wx, cy + bh * 0.3f, strokePaint)
            canvas.drawLine(cx + wx, cy - bh * 0.3f, cx + wx, cy + bh * 0.3f, strokePaint)
        }
    }

    private fun drawAlarmClock(canvas: Canvas, x: Float, cy: Float, w: Float, fgColor: Int) {
        val cx = x + w * 0.5f
        val r = w * 0.38f
        strokePaint.color = fgColor
        strokePaint.strokeWidth = Theme.dp(1.15f)
        strokePaint.strokeCap = Paint.Cap.ROUND
        canvas.drawCircle(cx, cy + Theme.dp(0.5f), r, strokePaint)
        canvas.drawLine(cx, cy + Theme.dp(0.5f), cx, cy - r * 0.45f, strokePaint)
        canvas.drawLine(cx, cy + Theme.dp(0.5f), cx + r * 0.5f, cy + Theme.dp(0.5f), strokePaint)
        canvas.drawLine(cx - r * 0.9f, cy - r * 0.75f, cx - r * 0.45f, cy - r * 1.15f, strokePaint)
        canvas.drawLine(cx + r * 0.45f, cy - r * 1.15f, cx + r * 0.9f, cy - r * 0.75f, strokePaint)
    }

    private fun drawPrivacyIndicator(
        canvas: Canvas,
        x: Float,
        cy: Float,
        w: Float,
        camera: Boolean,
        mic: Boolean,
        fgColor: Int,
        bgColor: Int,
    ) {
        val cx = x + w * 0.5f
        val r = w * 0.46f
        paint.style = Paint.Style.FILL
        paint.color = fgColor
        canvas.drawCircle(cx, cy, r, paint)

        // Inner camera lens / mic dot cutout
        paint.color = bgColor
        if (camera) {
            canvas.drawCircle(cx, cy, r * 0.42f, paint)
        } else if (mic) {
            tmpRect.set(cx - r * 0.25f, cy - r * 0.45f, cx + r * 0.25f, cy + r * 0.35f)
            canvas.drawRoundRect(tmpRect, r * 0.25f, r * 0.25f, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            if (leftHitRect.contains(event.x, event.y) && !host.isNotificationListenerEnabled()) {
                host.openNotificationListenerSettings()
                return true
            }
            if (rightHitRect.contains(event.x, event.y) && !statusInfo.hasBluetoothPermission()) {
                host.requestBluetoothPermission()
                return true
            }
        }
        return false
    }
}

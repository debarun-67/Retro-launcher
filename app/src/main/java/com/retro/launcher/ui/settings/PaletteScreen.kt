package com.retro.launcher.ui.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.retro.launcher.core.Palette
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import kotlin.math.min
import kotlin.math.roundToInt

/** One editor for all three saved mixes. Preview changes stay local until Apply. */
class PaletteScreen(context: Context, private val host: LauncherHost, private val prefs: Prefs) : View(context), Screen {
    override val view: View get() = this
    private var top = 0
    private var bottom = 0
    private var slot = prefs.themeId.removePrefix("palette_").toIntOrNull()?.coerceIn(1,3) ?: 1
    private val mixes = Array(3) { prefs.palette(it + 1) ?: Palette(Theme.bg, Theme.fg, Theme.dim) }
    private var channel = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    private var scale = 1f
    private var offset = 0f
    private var drag = -1
    private val buttons = mutableListOf<Pair<RectF, () -> Unit>>()
    private var pressed = -1
    override fun onInsetsChanged(topPx: Int, bottomPx: Int) { top = topPx; bottom = bottomPx; invalidate() }

    override fun onDraw(c: Canvas) {
        c.drawColor(Theme.bg)
        scale = min(width / 360f, (height - top - bottom) / 570f).coerceAtLeast(0.1f)
        offset = (width - 360 * scale) / 2
        c.save()
        c.translate(offset, top.toFloat())
        c.scale(scale, scale)
        val palette = mixes[slot - 1]
        val colors = intArrayOf(palette.background, palette.foreground, palette.accent)
        fun label(s: String, x: Float, y: Float, size: Float, color: Int = Theme.fg) {
            p.color = color
            p.style = Paint.Style.FILL
            p.textSize = size
            c.drawText(s, x, y, p)
        }
        fun box(rect: RectF, color: Int, fill: Boolean = true) {
            p.style = if (fill) Paint.Style.FILL else Paint.Style.STROKE
            p.strokeWidth = 1.4f
            p.color = color
            c.drawRect(rect, p)
        }
        buttons.clear()
        fun button(s: String, x: Float, y: Float, w: Float, selected: Boolean, action: () -> Unit) {
            val rect = RectF(x, y, x + w, y + 40)
            box(rect, Theme.fg, selected)
            label(s, rect.centerX() - s.length * 3.65f, y + 24, 12f, if (selected) Theme.bg else Theme.fg)
            buttons.add(rect to action)
        }
        label("<  Colour lab", 20f, 33f, 18f)
        buttons.add(RectF(0f, 0f, 166f, 50f) to { host.pop() })
        for (i in 0..2) button("MIX " + (i + 1), 20f + i * 109, 56f, 102f, slot == i + 1) { slot = i + 1 }
        val preview = RectF(20f, 112f, 340f, 231f)
        box(preview, colors[0])
        box(preview, Theme.dim, false)
        label("08:24", 35f, 180f, 55f, colors[1])
        label("MON   /   06   MAY", 37f, 211f, 13f, colors[2])
        for (i in 0..8) {
            val x = 243f + i % 3 * 27
            val y = 137f + i / 3 * 27
            box(RectF(x, y, x + 17, y + 17), colors[if (i % 2 == 0) 2 else 1], i % 2 == 0)
        }
        for ((i, name) in listOf("PAPER","INK","ACCENT").withIndex()) {
            button(name, 20f + i * 109, 249f, 102f, channel == i) { channel = i }
        }
        val value = colors[channel]
        label("#" + Palette.hex(value), 20f, 323f, 17f)
        label("TAP TO ENTER HEX", 193f, 322f, 12f, Theme.dim)
        buttons.add(RectF(20f, 296f, 340f, 339f) to {
            host.showInputOverlay("Hex colour", "RRGGBB", Palette.hex(value), allowEmpty = false) { raw ->
                val hex = raw.trim().removePrefix("#")
                if (hex.matches(Regex("[a-fA-F0-9]{6}"))) change(Color.parseColor("#$hex"))
                else android.widget.Toast.makeText(context, "Use six hex digits", android.widget.Toast.LENGTH_SHORT).show()
            }
        })
        for (i in 0..2) {
            val y = 365f + 44 * i
            val v = (value ushr (16 - i * 8)) and 255
            label("RGB"[i].toString(), 20f, y + 5, 14f)
            box(RectF(50f, y - 2, 290f, y + 2), Theme.dim)
            val x = 50 + 240 * v / 255f
            box(RectF(x - 5, y - 10, x + 5, y + 10), Theme.fg)
            label(v.toString(), 309f, y + 5, 13f)
        }
        val valid = palette.readable()
        label(if (valid) "Keeps your layout and wallpaper" else "Raise ink or accent contrast", 20f, 497f, 13f)
        button("RESET", 20f, 513f, 98f, false) { mixes[slot-1] = Palette(Theme.bg, Theme.fg, Theme.dim) }
        button("SAVE + APPLY", 131f, 513f, 209f, valid) {
            if (valid) {
                prefs.applyPalette(slot, palette)
                host.applyThemeAndRefresh()
                host.popToRoot()
            }
        }
        c.restore()
    }

    private fun change(color: Int) {
        val old = mixes[slot - 1]
        mixes[slot - 1] = when (channel) {
            0 -> old.copy(background = color)
            1 -> old.copy(foreground = color)
            else -> old.copy(accent = color)
        }
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = (event.x - offset) / scale
        val y = (event.y - top) / scale
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            pressed = buttons.indexOfFirst { it.first.contains(x, y) }
            drag = if (x in 39f..300f && y in 343f..474f) ((y - 343) / 44).toInt() else -1
        }
        if (drag >= 0 && event.actionMasked != MotionEvent.ACTION_CANCEL) {
            val shift = 16 - drag * 8
            val rgb = ((x - 50f) / 240 * 255).roundToInt().coerceIn(0, 255)
            val mix = mixes[slot - 1]
            val old = when (channel) { 0 -> mix.background; 1 -> mix.foreground; else -> mix.accent }
            change((old and (255 shl shift).inv()) or (rgb shl shift))
        }
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            buttons.getOrNull(pressed)?.let { (rect, action) -> if (rect.contains(x,y)) action() }
            invalidate()
        }
        return true
    }
}

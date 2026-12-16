package com.retro.launcher.ui

import android.graphics.RectF
import android.view.MotionEvent
import com.retro.launcher.core.DrawGestureRecognizer.StrokePt

/** Keep bends captured between frames, even on displays that batch touch events. */
fun MutableList<StrokePt>.appendSamples(event: MotionEvent, bounds: RectF? = null): Boolean {
    val start = size
    for (i in 0..event.historySize) {
        val x = if (i == event.historySize) event.x else event.getHistoricalX(i)
        val y = if (i == event.historySize) event.y else event.getHistoricalY(i)
        if (bounds != null && !bounds.contains(x, y)) continue
        val last = lastOrNull()
        if (last != null) {
            val dx = x - last.x
            val dy = y - last.y
            if (dx * dx + dy * dy < 6.25f) continue
        }
        add(StrokePt(x, y))
    }
    return size != start
}

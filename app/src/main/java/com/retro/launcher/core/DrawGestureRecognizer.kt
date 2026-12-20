package com.retro.launcher.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin retro Graffiti / multi-stroke gesture recognizer for launching apps and custom actions
 * by drawing letters (P, W, C, I, etc.) or custom multi-instance shapes in empty Home space.
 */
object DrawGestureRecognizer {

    data class StrokePt(val x: Float, val y: Float)

    data class MatchResult(
        val letter: String,
        val confidence: Float,
    )

    const val MULTI_INSTANCE_DELIM = "::"

    enum class Sensitivity(val limit: Float, val separation: Float) {
        RELAXED(0.145f, 0.017f),
        NORMAL(0.119f, 0.024f),
        STRICT(0.091f, 0.032f)
    }

    /**
     * Checks if a single stroke looks like a clean upward App Drawer swipe
     * (mostly straight upward line with minimal horizontal excursion).
     */
    fun isUpwardDrawerSwipe(stroke: List<StrokePt>, minRisePx: Float): Boolean {
        if (stroke.size < 2) return false
        val first = stroke.first()
        val last = stroke.last()
        val dyUp = first.y - last.y
        if (dyUp < minRisePx) return false
        var minX = first.x
        var maxX = first.x
        var minY = first.y
        var maxY = first.y
        for (p in stroke) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val spanX = maxX - minX
        val spanY = maxY - minY
        return dyUp >= polylineLength(stroke) * 0.90f && spanY >= minRisePx && spanX < max(minRisePx * 0.45f, spanY * 0.28f) && (first.y - minY) >= spanY * 0.8f
    }

    /**
     * Checks if a single stroke looks like a clean horizontal page swipe.
     */
    fun isHorizontalPageSwipe(stroke: List<StrokePt>, minSpanPx: Float): Int {
        if (stroke.size < 2) return 0
        val first = stroke.first()
        val last = stroke.last()
        val dx = last.x - first.x
        if (abs(dx) < minSpanPx || abs(dx) < polylineLength(stroke) * 0.90f) return 0
        var minX = first.x
        var maxX = first.x
        var minY = first.y
        var maxY = first.y
        for (p in stroke) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val spanX = maxX - minX
        val spanY = maxY - minY
        if (spanY >= max(minSpanPx * 0.45f, spanX * 0.28f)) return 0
        return if (dx < 0f) 1 else -1
    }

    /**
     * Returns true when a single stroke is just a straight vertical or horizontal stem/bar segment
     * that might be stroke 1 of an extended/multi-stroke letter (e.g., dotted 'i', 3-stroke 'I', 2-stroke 'P'/'T').
     */
    fun mightBeStemPrefix(stroke: List<StrokePt>): Boolean {
        if (stroke.size < 2) return false
        var minX = stroke[0].x
        var maxX = minX
        var minY = stroke[0].y
        var maxY = minY
        var pathLen = 0f
        for (i in stroke.indices) {
            val p = stroke[i]
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
            if (i > 0) pathLen += hypot(p.x - stroke[i - 1].x, p.y - stroke[i - 1].y)
        }
        val spanX = maxX - minX
        val spanY = maxY - minY
        val direct = hypot(stroke.last().x - stroke.first().x, stroke.last().y - stroke.first().y)
        val diag = hypot(spanX, spanY)
        return diag > 10f && direct >= pathLen * 0.78f && (spanX < spanY * 0.36f || spanY < spanX * 0.36f)
    }

    /**
     * True when the user might still be in the middle of writing an extended multi-stroke letter
     * (e.g. 'I' with top/bottom crossbars, dotted 'i', 'T', 'H', 'E', 'F', 'A', 'K', 'X', 2-stroke 'P',
     * or not yet confidently recognized as a finished shortcut).
     */
    fun shouldWaitForExtendedStroke(
        strokes: List<List<StrokePt>>,
        activeKeys: Set<String>,
        customEncodedTemplates: Map<String, String>,
    ): Boolean {
        if (strokes.isEmpty()) return false
        if (customEncodedTemplates.any { (key, encoded) ->
                key in activeKeys && decodeInstanceList(encoded).any { it.count { ch -> ch == '|' } >= strokes.size }
            }) return true
        if (strokes.size >= 4) return false
        if (strokes.size == 1 && mightBeStemPrefix(strokes.first())) return true
        return GestureMatcher.canContinue(strokes.size, activeKeys)
    }

    /** Encodes/decodes multiple handwriting variations saved for one shortcut key. */
    fun encodeInstanceList(instances: List<String>): String =
        instances.filter { it.isNotBlank() }.joinToString(MULTI_INSTANCE_DELIM)

    fun decodeInstanceList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(MULTI_INSTANCE_DELIM).map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun appendCustomInstance(existingRaw: String?, newEncoded: String, maxInstances: Int = 8): String {
        val list = decodeInstanceList(existingRaw).toMutableList()
        if (newEncoded.isNotBlank()) {
            list.add(newEncoded)
        }
        while (list.size > maxInstances) {
            list.removeAt(0)
        }
        return encodeInstanceList(list)
    }

    fun recognize(
        strokes: List<List<StrokePt>>,
        @Suppress("UNUSED_PARAMETER") activeLetters: Set<String> = emptySet(),
        customEncodedTemplates: Map<String, String> = emptyMap(),
        strict: Boolean = false,
        sensitivity: Sensitivity = if (strict) Sensitivity.STRICT else Sensitivity.NORMAL,
    ): MatchResult? = GestureMatcher.match(strokes, customEncodedTemplates, sensitivity)

    internal fun isDottedLowercaseI(strokes: List<List<StrokePt>>): Boolean {
        if (strokes.size != 2) return false
        val len0 = polylineLength(strokes[0])
        val len1 = polylineLength(strokes[1])
        val (stem, dot) = if (len0 >= len1) strokes[0] to strokes[1] else strokes[1] to strokes[0]
        val stemSpanY = abs(stem.last().y - stem.first().y)
        val stemSpanX = abs(stem.last().x - stem.first().x)
        val dotSpan = polylineLength(dot)
        if (stemSpanY < 24f || stemSpanX > stemSpanY * 0.16f || polylineLength(stem) > stemSpanY * 1.12f) return false
        // Dot should be compact compared to the vertical stem
        if (dotSpan > stemSpanY * 0.20f) return false
        val dotCy = dot.sumOf { it.y.toDouble() }.toFloat() / dot.size
        val stemTop = min(stem.first().y, stem.last().y)
        val dotCx = dot.sumOf { it.x.toDouble() }.toFloat() / dot.size
        val top = stem.minBy { it.y }
        return abs(dotCx - top.x) < stemSpanY * 0.16f &&
            dotCy in (stemTop - stemSpanY * 0.55f)..(stemTop + stemSpanY * 0.05f)
    }

    fun encodeStrokes(strokes: List<List<StrokePt>>): String {
        if (strokes.size !in 1..16 || strokes.any { it.size < 2 }) return ""
        val cleaned = strokes
        val flat = cleaned.flatten()
        var minX = flat[0].x
        var maxX = minX
        var minY = flat[0].y
        var maxY = minY
        for (p in flat) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val bw = (maxX - minX).coerceAtLeast(0.0001f)
        val bh = (maxY - minY).coerceAtLeast(0.0001f)
        val sc = max(bw, bh)
        if (!sc.isFinite() || sc < 32f) return ""
        val ox = (sc - bw) * 0.5f
        val oy = (sc - bh) * 0.5f

        val parts = ArrayList<String>(cleaned.size)
        for (s in cleaned) {
            val sNorm = s.map { StrokePt((it.x - minX + ox) / sc, (it.y - minY + oy) / sc) }
            val pts = resample(sNorm, 32)
            parts.add(pts.joinToString(";") { "${(it.x * 1000).toInt()},${(it.y * 1000).toInt()}" })
        }
        return parts.joinToString("|")
    }

    fun decodeStrokes(raw: String?): List<List<StrokePt>> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<List<StrokePt>>()
        for (strokeStr in raw.split('|')) {
            val pts = ArrayList<StrokePt>()
            for (pair in strokeStr.split(';')) {
                val xy = pair.split(',')
                if (xy.size == 2) {
                    val x = xy[0].toFloatOrNull()?.div(1000f)
                    val y = xy[1].toFloatOrNull()?.div(1000f)
                    if (x != null && y != null && x.isFinite() && y.isFinite()) pts.add(StrokePt(x, y))
                }
            }
            if (pts.size >= 2) out.add(pts)
        }
        return out
    }

    private fun polylineLength(pts: List<StrokePt>): Float {
        var len = 0f
        for (i in 1 until pts.size) {
            len += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        }
        return len
    }

    internal fun resample(src: List<StrokePt>, n: Int): List<StrokePt> {
        val length = polylineLength(src)
        if (length < 0.00001f) return List(n) { src.first() }
        val result = ArrayList<StrokePt>(n)
        result.add(src.first())
        var walked = 0f
        for (i in 1 until src.size) {
            val a = src[i - 1]
            val b = src[i]
            val d = hypot(b.x - a.x, b.y - a.y)
            if (d == 0f) continue
            while (result.size < n - 1 && length * result.size / (n - 1) <= walked + d) {
                val f = ((length * result.size / (n - 1) - walked) / d).coerceIn(0f, 1f)
                result.add(StrokePt(a.x + f * (b.x - a.x), a.y + f * (b.y - a.y)))
            }
            walked += d
        }
        while (result.size < n) result.add(src.last())
        return result
    }
}

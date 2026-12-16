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

    private const val RESAMPLE_N = 32
    const val MULTI_INSTANCE_DELIM = "::"

    private data class LetterTemplate(
        val letter: String,
        val resampled: List<StrokePt>,
        val endGapRatio: Float,
        val multiStrokeCloud: Boolean = false,
    )

    private val builtInTemplates: List<LetterTemplate> by lazy { buildBuiltInTemplates() }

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
        return spanY >= minRisePx && spanX < max(minRisePx * 0.45f, spanY * 0.28f) && (first.y - minY) >= spanY * 0.8f
    }

    /**
     * Checks if a single stroke looks like a clean horizontal page swipe.
     */
    fun isHorizontalPageSwipe(stroke: List<StrokePt>, minSpanPx: Float): Int {
        if (stroke.size < 2) return 0
        val first = stroke.first()
        val last = stroke.last()
        val dx = last.x - first.x
        if (abs(dx) < minSpanPx) return 0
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
        // Give a partially drawn custom sign time to finish without delaying unrelated signs.
        val input by lazy { normalizeAndResampleStrokes(strokes) }
        for ((key, encoded) in customEncodedTemplates) {
            if (key !in activeKeys) continue
            for (instance in decodeInstanceList(encoded)) {
                if (instance.count { it == '|' } < strokes.size) continue
                val saved = decodeStrokes(instance)
                if (saved.size <= strokes.size) continue
                val prefix = normalizeAndResampleStrokes(saved.take(strokes.size))
                if (chamferDistance(input, prefix) <= 0.11f) return true
            }
        }
        if (strokes.size >= 3) return false
        val first = strokes[0]
        if (strokes.size == 1 && mightBeStemPrefix(first)) return true
        // Wait if 1-2 strokes could still be an extended letter like 'T' (- + |) or serif 'I' (- + | + -)
        if (strokes.size == 2 && mightBeStemPrefix(first) && mightBeStemPrefix(strokes[1])) return true
        val quick = recognize(strokes, activeKeys, customEncodedTemplates)
        // If not yet confidently recognized into an active shortcut, give user grace time to add/extend strokes
        return quick == null || quick.letter !in activeKeys || quick.confidence < 0.85f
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

    /**
     * Recognizes one or more drawn strokes into a shortcut key (A-Z or custom shape name).
     */
    fun recognize(
        strokes: List<List<StrokePt>>,
        // Keep the public call signature. Assignments must never bias recognition.
        @Suppress("UNUSED_PARAMETER") activeLetters: Set<String> = emptySet(),
        customEncodedTemplates: Map<String, String> = emptyMap(),
        strict: Boolean = false,
    ): MatchResult? {
        val cleaned = strokes.filter { it.size >= 2 }
        if (cleaned.isEmpty()) return null

        val combined = ArrayList<StrokePt>()
        for (s in cleaned) combined.addAll(s)

        val (_, aspectRatio, boxDiag) = normalizeWithBounds(combined)
        if (boxDiag < 32f || cleaned.size > RESAMPLE_N / 2) return null

        val normPts = normalizeAndResampleStrokes(cleaned)
        val userReversed = normPts.asReversed()
        val endGap = hypot(normPts.last().x - normPts.first().x, normPts.last().y - normPts.first().y)
        val normPathLen = polylineLength(normPts).coerceAtLeast(0.001f)
        val maxDev = maxChordDeviation(normPts)
        val (revX, revY) = countSignificantReversals(normPts, minSwing = 0.14f)
        val isMonotonicSlashOrDash =
            cleaned.size == 1 && (
                (endGap > normPathLen * 0.85f && maxDev < 0.14f) ||
                    (revX == 0 && revY == 0 && maxDev < 0.22f)
                )

        val bestScoreByLetter = HashMap<String, Float>()
        fun recordCandidate(letter: String, dist: Float) {
            val prev = bestScoreByLetter[letter]
            if (prev == null || dist < prev) bestScoreByLetter[letter] = dist
        }

        // Closed shapes have no natural starting point. Compare their outlines
        // only when both paths close and have comparable lengths.
        fun shapeDistance(template: List<StrokePt>, multiStroke: Boolean): Float {
            val ordered = min(directedDistance(normPts, template), directedDistance(userReversed, template))
            if (multiStroke) return min(ordered, chamferDistance(normPts, template))
            val gap = hypot(template.first().x - template.last().x, template.first().y - template.last().y)
            val lengthRatio = normPathLen / polylineLength(template).coerceAtLeast(0.001f)
            if (lengthRatio !in 0.72f..1.35f) return if (strict) Float.MAX_VALUE else ordered
            if (endGap <= 0.18f && gap <= 0.18f) return min(ordered, chamferDistance(normPts, template))
            // Allow corners to fall at slightly different positions along an open path.
            if (ordered > 0.19f) return ordered
            return min(ordered, ordered * 0.55f + chamferDistance(normPts, template) * 0.45f)
        }

        // 3. Score ALL user-recorded custom shape instances (multiple instances per key)
        for ((rawKey, encodedList) in customEncodedTemplates) {
            val key = rawKey.trim().uppercase()
            if (key.isEmpty()) continue
            for (encoded in decodeInstanceList(encodedList)) {
                val customStrokes = decodeStrokes(encoded)
                if (customStrokes.size != cleaned.size) continue
                val cPts = normalizeAndResampleStrokes(customStrokes)
                recordCandidate(key, shapeDistance(cPts, cleaned.size > 1))
            }
        }

        // A faithful recording can deliberately override a built-in letter. Competing
        // recordings still have to be distinguishable, even for assigned shortcuts.
        val closestCustom = bestScoreByLetter.minByOrNull { it.value }
        if (closestCustom != null && closestCustom.value <= 0.075f) {
            return selectMatch(bestScoreByLetter, strict)
        }

        // Compare stems against custom candidates too, so they cannot bypass rejection.
        if (cleaned.size == 1 && aspectRatio < 0.15f) {
            val span = hypot(combined.last().x - combined.first().x, combined.last().y - combined.first().y)
            if (span > polylineLength(combined) * 0.94f && maxDev < 0.075f) {
                recordCandidate("I", 0.026f)
            }
        }
        if (cleaned.size == 2 && aspectRatio < 0.38f && isDottedLowercaseI(cleaned)) {
            recordCandidate("I", 0.031f)
        }

        // 4. Score built-in A-Z templates only if gesture is NOT a bare straight/bowed slash or dash
        if (!isMonotonicSlashOrDash && cleaned.size <= 4) {
            val upperRightLoop = hasUpperRightLoopBias(normPts)
            val wValleys = hasWValleyProfile(normPts) && revY >= 2 && normPathLen >= 1.65f
            val mPeaks = hasMPeakProfile(normPts) && revY >= 2 && normPathLen >= 1.65f
            for (tpl in builtInTemplates) {
                var d = shapeDistance(tpl.resampled, cleaned.size > 1 && (tpl.multiStrokeCloud || tpl.letter == "P"))
                if (cleaned.size > 1 && !tpl.multiStrokeCloud && tpl.letter != "P") {
                    d = min(d, chamferDistance(normPts, tpl.resampled) * 0.72f + d * 0.28f)
                }
                if (tpl.letter == "C" && endGap < 0.24f) d += 0.16f
                if (tpl.letter == "O" && endGap > 0.36f) d += 0.18f
                if (tpl.letter == "I" && upperRightLoop) d += 0.20f
                if (tpl.letter == "W" && !wValleys) continue
                if (tpl.letter == "M" && !mPeaks) d += 0.35f
                if (tpl.letter == "P" && !upperRightLoop) continue
                if (cleaned.size == 1 && maxDev < 0.11f) d += 0.28f
                recordCandidate(tpl.letter, d)
            }
        }

        return selectMatch(bestScoreByLetter, strict)
    }

    // Distances are measured in fractions of the longest side of the drawing.
    // Compare distinct keys so multiple examples of one sign never compete.
    private fun selectMatch(scores: Map<String, Float>, strict: Boolean): MatchResult? {
        val best = scores.minByOrNull { it.value } ?: return null
        val limit = if (strict) 0.084f else 0.11f
        val margin = if (strict) 0.034f else 0.022f
        if (!best.value.isFinite() || best.value > limit) return null
        if (scores.any { (key, distance) ->
                key != best.key && distance - best.value < margin
            }) return null
        return MatchResult(best.key, 1f - best.value / 0.44f)
    }

    private fun isDottedLowercaseI(strokes: List<List<StrokePt>>): Boolean {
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

    private fun normalizeAndResampleStrokes(cleaned: List<List<StrokePt>>): List<StrokePt> {
        if (cleaned.size == 1) {
            val (norm, _, _) = normalizeWithBounds(cleaned[0])
            return resample(norm, RESAMPLE_N)
        }
        val flat = ArrayList<StrokePt>()
        for (s in cleaned) flat.addAll(s)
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
        val ox = (sc - bw) * 0.5f
        val oy = (sc - bh) * 0.5f

        val lens = cleaned.map { polylineLength(it).coerceAtLeast(0.0001f) }
        val sumLen = lens.sum().coerceAtLeast(0.0001f)
        val out = ArrayList<StrokePt>(RESAMPLE_N)
        var remaining = RESAMPLE_N
        for (i in cleaned.indices) {
            val minNeed = 2 * (cleaned.lastIndex - i)
            val count = if (i == cleaned.lastIndex) {
                remaining.coerceAtLeast(2)
            } else {
                ((lens[i] / sumLen) * RESAMPLE_N).toInt().coerceIn(2, (remaining - minNeed).coerceAtLeast(2))
            }
            val sNorm = cleaned[i].map { StrokePt((it.x - minX + ox) / sc, (it.y - minY + oy) / sc) }
            out.addAll(resample(sNorm, count))
            remaining -= count
        }
        return out
    }

    fun encodeStrokes(strokes: List<List<StrokePt>>): String {
        val cleaned = strokes.filter { it.size >= 2 }
        if (cleaned.isEmpty()) return ""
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
        val ox = (sc - bw) * 0.5f
        val oy = (sc - bh) * 0.5f

        val parts = ArrayList<String>(cleaned.size)
        for (s in cleaned) {
            val sNorm = s.map { StrokePt((it.x - minX + ox) / sc, (it.y - minY + oy) / sc) }
            val pts = resample(sNorm, 16)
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
                    if (x != null && y != null) pts.add(StrokePt(x, y))
                }
            }
            if (pts.size >= 2) out.add(pts)
        }
        return out
    }

    private fun hasUpperRightLoopBias(pts: List<StrokePt>): Boolean {
        var upperRight = 0
        var lowerRight = 0
        for (p in pts) {
            if (p.x > 0.48f) {
                if (p.y < 0.56f) upperRight++ else lowerRight++
            }
        }
        return upperRight >= 5 && lowerRight <= 4
    }

    private fun hasWValleyProfile(pts: List<StrokePt>): Boolean {
        if (pts.size < 8) return false
        var bottomVisits = 0
        var lastWasBottom = false
        for (p in pts) {
            val isBottom = p.y > 0.65f
            if (isBottom && !lastWasBottom) bottomVisits++
            lastWasBottom = isBottom
        }
        return bottomVisits >= 2
    }

    private fun hasMPeakProfile(pts: List<StrokePt>): Boolean {
        if (pts.size < 8) return false
        var topVisits = 0
        var lastWasTop = false
        for (p in pts) {
            val isTop = p.y < 0.35f
            if (isTop && !lastWasTop) topVisits++
            lastWasTop = isTop
        }
        return topVisits >= 2
    }

    private fun maxChordDeviation(pts: List<StrokePt>): Float {
        if (pts.size < 3) return 0f
        val a = pts.first()
        val b = pts.last()
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        if (len < 0.001f) {
            var maxD = 0f
            for (p in pts) maxD = max(maxD, hypot(p.x - a.x, p.y - a.y))
            return maxD
        }
        var maxDev = 0f
        for (p in pts) {
            val area2 = abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x)
            val d = area2 / len
            if (d > maxDev) maxDev = d
        }
        return maxDev
    }

    /** Counts genuine direction reversals along X and Y ignoring tiny jitter below [minSwing]. */
    private fun countSignificantReversals(pts: List<StrokePt>, minSwing: Float): Pair<Int, Int> {
        if (pts.size < 3) return 0 to 0
        var revX = 0
        var dirX = 0
        var anchorX = pts[0].x
        var revY = 0
        var dirY = 0
        var anchorY = pts[0].y
        for (i in 1 until pts.size) {
            val px = pts[i].x
            val py = pts[i].y
            val dx = px - anchorX
            if (abs(dx) >= minSwing) {
                val nd = if (dx > 0f) 1 else -1
                if (dirX != 0 && nd != dirX) revX++
                dirX = nd
                anchorX = px
            } else if ((dirX > 0 && px > anchorX) || (dirX < 0 && px < anchorX)) {
                anchorX = px
            }
            val dy = py - anchorY
            if (abs(dy) >= minSwing) {
                val nd = if (dy > 0f) 1 else -1
                if (dirY != 0 && nd != dirY) revY++
                dirY = nd
                anchorY = py
            } else if ((dirY > 0 && py > anchorY) || (dirY < 0 && py < anchorY)) {
                anchorY = py
            }
        }
        return revX to revY
    }

    private fun normalizeWithBounds(pts: List<StrokePt>): Triple<List<StrokePt>, Float, Float> {
        var minX = pts[0].x
        var maxX = minX
        var minY = pts[0].y
        var maxY = minY
        for (p in pts) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val w = (maxX - minX).coerceAtLeast(0.0001f)
        val h = (maxY - minY).coerceAtLeast(0.0001f)
        val scale = max(w, h)
        val offX = (scale - w) * 0.5f
        val offY = (scale - h) * 0.5f
        val out = ArrayList<StrokePt>(pts.size)
        for (p in pts) {
            out.add(StrokePt((p.x - minX + offX) / scale, (p.y - minY + offY) / scale))
        }
        return Triple(out, w / h, hypot(maxX - minX, maxY - minY))
    }

    private fun polylineLength(pts: List<StrokePt>): Float {
        var len = 0f
        for (i in 1 until pts.size) {
            len += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        }
        return len
    }

    private fun resample(src: List<StrokePt>, n: Int): List<StrokePt> {
        if (src.isEmpty()) return emptyList()
        if (src.size == 1) return List(n) { src[0] }
        val pts = src.toMutableList()
        val totalLen = polylineLength(pts).coerceAtLeast(0.0001f)
        val step = totalLen / (n - 1)
        var acc = 0f
        val out = ArrayList<StrokePt>(n)
        out.add(pts[0])
        var i = 1
        while (i < pts.size) {
            val prev = pts[i - 1]
            val cur = pts[i]
            val d = hypot(cur.x - prev.x, cur.y - prev.y)
            if (acc + d >= step) {
                val t = ((step - acc) / d).coerceIn(0f, 1f)
                val q = StrokePt(prev.x + t * (cur.x - prev.x), prev.y + t * (cur.y - prev.y))
                out.add(q)
                pts.add(i, q)
                acc = 0f
            } else {
                acc += d
            }
            i++
        }
        while (out.size < n) out.add(pts.last())
        if (out.size > n) return out.subList(0, n)
        return out
    }

    private fun directedDistance(a: List<StrokePt>, b: List<StrokePt>): Float {
        val count = min(a.size, b.size)
        if (count == 0) return 1f
        var sum = 0f
        for (i in 0 until count) {
            sum += hypot(a[i].x - b[i].x, a[i].y - b[i].y)
        }
        return sum / count
    }

    private fun chamferDistance(a: List<StrokePt>, b: List<StrokePt>): Float {
        // Evaluate each point pair once. Only the nearest distances need square roots.
        val nearestB = FloatArray(b.size) { Float.MAX_VALUE }
        var sumA = 0f
        for (pa in a) {
            var best = Float.MAX_VALUE
            for (j in b.indices) {
                val dx = pa.x - b[j].x
                val dy = pa.y - b[j].y
                val distance = dx * dx + dy * dy
                if (distance < best) best = distance
                if (distance < nearestB[j]) nearestB[j] = distance
            }
            sumA += kotlin.math.sqrt(best)
        }
        var sumB = 0f
        for (distance in nearestB) sumB += kotlin.math.sqrt(distance)
        return (sumA / a.size + sumB / b.size) * 0.5f
    }

    private fun pt(x: Float, y: Float) = StrokePt(x, y)

    private fun tpl(letter: String, vararg coords: Float, cloud: Boolean = false): LetterTemplate {
        val raw = ArrayList<StrokePt>(coords.size / 2)
        var i = 0
        while (i + 1 < coords.size) {
            raw.add(pt(coords[i], coords[i + 1]))
            i += 2
        }
        val (norm, _, _) = normalizeWithBounds(raw)
        val res = resample(norm, RESAMPLE_N)
        val gap = hypot(res.last().x - res.first().x, res.last().y - res.first().y)
        return LetterTemplate(letter, res, gap, cloud)
    }

    private fun buildBuiltInTemplates(): List<LetterTemplate> = listOf(
        // P variants: bottom-up loop, top-down retrace, lowercase descender p, clockwise/CCW loop, cursive p
        tpl("P", 0.25f, 0.95f, 0.25f, 0.05f, 0.68f, 0.05f, 0.85f, 0.22f, 0.72f, 0.48f, 0.25f, 0.50f),
        tpl("P", 0.25f, 0.05f, 0.25f, 0.95f, 0.25f, 0.05f, 0.72f, 0.08f, 0.85f, 0.26f, 0.68f, 0.48f, 0.25f, 0.48f),
        tpl("P", 0.25f, 0.05f, 0.25f, 0.95f, 0.25f, 0.05f, 0.75f, 0.05f, 0.88f, 0.25f, 0.75f, 0.48f, 0.25f, 0.48f),
        tpl("P", 0.25f, 0.48f, 0.72f, 0.46f, 0.85f, 0.24f, 0.70f, 0.06f, 0.25f, 0.08f, 0.25f, 0.95f),
        tpl("P", 0.25f, 0.05f, 0.25f, 0.95f, 0.25f, 0.15f, 0.78f, 0.18f, 0.85f, 0.36f, 0.68f, 0.52f, 0.25f, 0.50f),
        // W variants: sharp W, rounded uu-w, narrow/wide W, cursive tail W
        tpl("W", 0.05f, 0.10f, 0.26f, 0.90f, 0.50f, 0.35f, 0.74f, 0.90f, 0.95f, 0.10f),
        tpl("W", 0.05f, 0.12f, 0.20f, 0.85f, 0.35f, 0.88f, 0.50f, 0.40f, 0.65f, 0.88f, 0.80f, 0.85f, 0.95f, 0.12f),
        tpl("W", 0.08f, 0.12f, 0.25f, 0.90f, 0.50f, 0.18f, 0.75f, 0.90f, 0.92f, 0.12f),
        tpl("W", 0.06f, 0.15f, 0.22f, 0.78f, 0.38f, 0.90f, 0.52f, 0.50f, 0.68f, 0.90f, 0.85f, 0.78f, 0.95f, 0.15f),
        // C variants: classic arc, wide crescent, tight '<' arc, bottom-up reversed handled automatically
        tpl("C", 0.85f, 0.18f, 0.55f, 0.05f, 0.22f, 0.18f, 0.10f, 0.50f, 0.22f, 0.82f, 0.55f, 0.95f, 0.85f, 0.82f),
        tpl("C", 0.75f, 0.12f, 0.40f, 0.08f, 0.15f, 0.40f, 0.18f, 0.76f, 0.50f, 0.92f, 0.85f, 0.82f),
        tpl("C", 0.80f, 0.14f, 0.20f, 0.50f, 0.80f, 0.86f),
        tpl("C", 0.88f, 0.26f, 0.60f, 0.08f, 0.24f, 0.20f, 0.12f, 0.52f, 0.26f, 0.85f, 0.62f, 0.92f, 0.88f, 0.74f),
        // Serifed I (classic 1-stroke & multi-stroke top bar + stem + bottom bar cloud)
        tpl("I", 0.25f, 0.08f, 0.75f, 0.08f, 0.50f, 0.08f, 0.50f, 0.92f, 0.25f, 0.92f, 0.75f, 0.92f, cloud = true),
        tpl("I", 0.20f, 0.10f, 0.80f, 0.10f, 0.50f, 0.10f, 0.50f, 0.90f, 0.80f, 0.90f, 0.20f, 0.90f, cloud = true),
        // Extended lowercase j/i-hook variant (straight down + slight bottom tick + top)
        tpl("I", 0.50f, 0.10f, 0.50f, 0.85f, 0.62f, 0.92f),
        // A
        tpl("A", 0.10f, 0.92f, 0.50f, 0.08f, 0.90f, 0.92f),
        tpl("A", 0.12f, 0.92f, 0.50f, 0.08f, 0.88f, 0.92f, 0.72f, 0.60f, 0.24f, 0.60f, cloud = true),
        // B
        tpl("B", 0.20f, 0.95f, 0.20f, 0.05f, 0.72f, 0.12f, 0.78f, 0.34f, 0.25f, 0.48f, 0.80f, 0.62f, 0.76f, 0.88f, 0.20f, 0.95f, cloud = true),
        // D
        tpl("D", 0.20f, 0.05f, 0.20f, 0.95f, 0.20f, 0.05f, 0.75f, 0.15f, 0.90f, 0.50f, 0.75f, 0.85f, 0.20f, 0.95f, cloud = true),
        tpl("D", 0.22f, 0.95f, 0.22f, 0.05f, 0.75f, 0.18f, 0.88f, 0.52f, 0.72f, 0.88f, 0.22f, 0.95f),
        // E & F
        tpl("E", 0.85f, 0.10f, 0.20f, 0.10f, 0.20f, 0.50f, 0.70f, 0.50f, 0.20f, 0.50f, 0.20f, 0.90f, 0.85f, 0.90f, cloud = true),
        tpl("F", 0.85f, 0.10f, 0.20f, 0.10f, 0.20f, 0.92f, 0.20f, 0.50f, 0.72f, 0.50f, cloud = true),
        // G
        tpl("G", 0.82f, 0.20f, 0.48f, 0.06f, 0.15f, 0.25f, 0.12f, 0.68f, 0.48f, 0.94f, 0.85f, 0.78f, 0.85f, 0.52f, 0.52f, 0.52f),
        // H, J, K, L
        tpl("H", 0.18f, 0.08f, 0.18f, 0.92f, 0.18f, 0.50f, 0.82f, 0.50f, 0.82f, 0.08f, 0.82f, 0.92f, cloud = true),
        tpl("J", 0.75f, 0.08f, 0.75f, 0.72f, 0.55f, 0.92f, 0.25f, 0.85f, 0.18f, 0.65f),
        tpl("K", 0.20f, 0.08f, 0.20f, 0.92f, 0.20f, 0.52f, 0.82f, 0.10f, 0.24f, 0.52f, 0.84f, 0.92f, cloud = true),
        tpl("L", 0.20f, 0.08f, 0.20f, 0.90f, 0.88f, 0.90f, cloud = true),
        // M, N, O
        tpl("M", 0.05f, 0.90f, 0.22f, 0.10f, 0.50f, 0.62f, 0.78f, 0.10f, 0.95f, 0.90f),
        tpl("M", 0.06f, 0.90f, 0.20f, 0.18f, 0.35f, 0.12f, 0.50f, 0.65f, 0.65f, 0.12f, 0.80f, 0.18f, 0.94f, 0.90f),
        tpl("N", 0.15f, 0.90f, 0.15f, 0.10f, 0.85f, 0.90f, 0.85f, 0.10f),
        tpl("O", 0.50f, 0.06f, 0.15f, 0.22f, 0.08f, 0.52f, 0.18f, 0.84f, 0.50f, 0.94f, 0.84f, 0.82f, 0.92f, 0.50f, 0.82f, 0.18f, 0.50f, 0.06f),
        // Q, R, S, T, U, V, X, Y, Z
        tpl("Q", 0.50f, 0.08f, 0.15f, 0.30f, 0.15f, 0.72f, 0.50f, 0.88f, 0.82f, 0.68f, 0.82f, 0.28f, 0.50f, 0.08f, 0.55f, 0.60f, 0.92f, 0.95f, cloud = true),
        tpl("R", 0.22f, 0.95f, 0.22f, 0.06f, 0.74f, 0.10f, 0.82f, 0.32f, 0.25f, 0.50f, 0.85f, 0.95f, cloud = true),
        tpl("S", 0.82f, 0.18f, 0.48f, 0.06f, 0.18f, 0.22f, 0.30f, 0.44f, 0.75f, 0.56f, 0.85f, 0.78f, 0.52f, 0.94f, 0.15f, 0.82f),
        tpl("T", 0.10f, 0.10f, 0.90f, 0.10f, 0.50f, 0.10f, 0.50f, 0.92f, cloud = true),
        tpl("U", 0.15f, 0.10f, 0.18f, 0.74f, 0.50f, 0.92f, 0.82f, 0.74f, 0.85f, 0.10f),
        tpl("V", 0.10f, 0.10f, 0.50f, 0.90f, 0.90f, 0.10f),
        // Trace back to the centre instead of connecting the ends of the two diagonals.
        tpl("X", 0.12f, 0.10f, 0.88f, 0.90f, 0.50f, 0.50f, 0.88f, 0.10f, 0.12f, 0.90f, cloud = true),
        tpl("X", 0.12f, 0.10f, 0.88f, 0.90f, 0.88f, 0.10f, 0.12f, 0.90f, cloud = true),
        tpl("Y", 0.12f, 0.10f, 0.50f, 0.52f, 0.88f, 0.10f, 0.50f, 0.52f, 0.50f, 0.94f, cloud = true),
        tpl("Z", 0.10f, 0.12f, 0.90f, 0.12f, 0.10f, 0.88f, 0.90f, 0.88f),
    )
}

package com.retro.launcher.core

import com.retro.launcher.core.DrawGestureRecognizer.MatchResult
import com.retro.launcher.core.DrawGestureRecognizer.Sensitivity
import com.retro.launcher.core.DrawGestureRecognizer.StrokePt
import kotlin.math.*

/** A point always belongs to one pen stroke. Distances use the whole sign's bounding box. */
internal object GestureMatcher {
    private const val N = 32
    private const val REJECT = 5f
    private fun dist(a: StrokePt, b: StrokePt) = hypot(a.x - b.x, a.y - b.y)

    private class Path(val points: List<StrokePt>) {
        val length = (1 until N).sumOf { dist(points[it], points[it-1]).toDouble() }.toFloat()
        val gap = dist(points.first(), points.last())
        val closed = length > 0.65f && gap < min(0.18f, length * 0.10f)
        val tangents = Array(N) { i ->
            val a = points[max(0, i-2)]
            val b = points[min(N-1, i+2)]
            val d = dist(a,b).coerceAtLeast(0.001f)
            StrokePt((b.x-a.x)/d, (b.y-a.y)/d)
        }
    }

    private class Shape(val paths: List<Path>, val aspect: Float)
    private data class Sample(val key: String, val shape: Shape)

    // Correct moderate differences in handwriting proportions without inflating flat scribbles.
    private fun prepare(strokes: List<List<StrokePt>>, minSpan: Float): Shape? {
        if (strokes.size !in 1..16 || strokes.any { it.size < 2 }) return null
        val points = strokes.flatten()
        if (points.any { !it.x.isFinite() || !it.y.isFinite() }) return null
        val left = points.minOf { it.x }
        val top = points.minOf { it.y }
        val w = points.maxOf { it.x } - left
        val h = points.maxOf { it.y } - top
        val span = max(w,h)
        if (!span.isFinite() || span < minSpan) return null
        val sx = max(span * 0.55f, w * 0.82f + span * 0.18f)
        val sy = max(span * 0.55f, h * 0.82f + span * 0.18f)
        val paths = strokes.map { stroke ->
            val scaled = stroke.map { StrokePt((it.x-left-w/2)/sx, (it.y-top-h/2)/sy) }
            Path(DrawGestureRecognizer.resample(scaled,N))
        }
        return Shape(paths, (w-h)/span)
    }

    private val letters by lazy {
        LetterSamples.all().map { (key, paths) -> Sample(key, requireNotNull(prepare(paths,0.001f))) }
            .groupBy { it.shape.paths.size }
    }

    fun canContinue(count: Int, keys: Set<String>) =
        letters.any { (size, samples) -> size > count && samples.any { it.key in keys } }

    private var lastSaved: Map<String, String> = emptyMap()
    private var cache: Map<Int, List<Sample>> = emptyMap()

    @Synchronized
    private fun recordings(saved: Map<String, String>, count: Int): List<Sample> {
        if (lastSaved != saved) {
            cache = saved.flatMap { (name, raw) ->
                val key = name.trim().uppercase()
                if (key.isBlank()) emptyList() else DrawGestureRecognizer.decodeInstanceList(raw).takeLast(8).mapNotNull {
                    prepare(DrawGestureRecognizer.decodeStrokes(it),0.001f)?.let { s -> Sample(key,s) }
                }
            }.groupBy { it.shape.paths.size }
            lastSaved = saved.toMap()
        }
        return cache[count].orEmpty()
    }

    fun match(strokes: List<List<StrokePt>>, saved: Map<String,String>, mode: Sensitivity): MatchResult? {
        val input = prepare(strokes,32f) ?: return null
        val scores = mutableMapOf<String,Float>()
        fun record(key: String, cost: Float) {
            if (cost < (scores[key] ?: REJECT)) scores[key] = cost
        }
        fun winner(): MatchResult? {
            val first = scores.minByOrNull { it.value } ?: return null
            val next = scores.filterKeys { it != first.key }.values.minOrNull() ?: REJECT
            if (first.value > mode.limit || next - first.value < mode.separation) return null
            return MatchResult(first.key, (1f - first.value / 0.40f).coerceIn(0f,1f))
        }
        for (sample in recordings(saved, strokes.size)) record(sample.key, compare(input,sample.shape))
        // A close recording can intentionally replace a letter. Still compare all other saved keys.
        if (scores.values.any { it <= 0.066f }) return winner()

        val single = input.paths.singleOrNull()
        if (single != null) {
            val straight = single.gap > single.length * 0.94f
            if (straight && input.aspect < -0.86f) record("I", 0.03f)
            if (straight || input.aspect > 0.77f) return winner()
        } else if (DrawGestureRecognizer.isDottedLowercaseI(strokes)) {
            record("I", 0.03f)
        }
        for (sample in letters[strokes.size].orEmpty()) {
            if (single != null) {
                when (sample.key) {
                    "U", "V" -> if (hasInteriorPeak(single)) continue
                    "W", "M" -> if (input.aspect > 0.64f || !zigzag(single,sample.key == "W")) continue
                    "C" -> if (single.gap < 0.29f || min(single.points.first().x,single.points.last().x) < 0.02f) continue
                    "O" -> if (!single.closed) continue
                }
            }
            record(sample.key,compare(input,sample.shape))
        }
        return winner()
    }

    // A U or V has a single valley. A rise between two valleys is evidence against both.
    private fun hasInteriorPeak(path: Path): Boolean {
        var bottom = -1f
        var peak = 1f
        for (p in path.points) {
            if (p.y > peak + 0.13f) return true
            bottom = max(bottom,p.y)
            if (bottom - p.y > 0.13f) peak = min(peak,p.y)
        }
        return false
    }

    // Count full vertical excursions, ignoring small changes of direction near the corners.
    private fun zigzag(path: Path, w: Boolean): Boolean {
        val pts = path.points
        val sign = if (w) 1 else -1
        if (abs(pts.first().x-pts.last().x) < 0.56f ||
            max(pts.first().y*sign,pts.last().y*sign) > -0.04f) return false
        var extreme = pts.first().y*sign
        var direction = 1
        var turns = 0
        for (p in pts) {
            val y = p.y*sign
            if ((y-extreme)*direction > 0) extreme = y
            else if ((extreme-y)*direction > 0.235f) {
                if (direction == 1 && extreme < 0.08f) return false
                turns++
                extreme = y
                direction = -direction
            }
        }
        return turns == 3
    }

    private fun compare(a: Shape,b: Shape): Float {
        val aspect = abs(a.aspect-b.aspect)
        if (aspect > 0.62f) return REJECT
        val n = a.paths.size
        val cost = if (n == 1) pathCost(a.paths[0], b.paths[0]) else {
            val costs = Array(n) { i -> FloatArray(n) { j -> pathCost(a.paths[i], b.paths[j]) } }
            assignment(costs)
        }
        return cost + 0.045f * aspect
    }

    // Minimum-cost one-to-one assignment. A single good stroke cannot cover two missing strokes.
    private fun assignment(cost: Array<FloatArray>): Float {
        val n = cost.size
        val u = FloatArray(n+1)
        val v = FloatArray(n+1)
        val row = IntArray(n+1)
        val from = IntArray(n+1)
        for (i in 1..n) {
            row[0] = i
            var col = 0
            val best = FloatArray(n+1) { Float.POSITIVE_INFINITY }
            val used = BooleanArray(n+1)
            do {
                used[col] = true
                val r = row[col]
                var delta = Float.POSITIVE_INFINITY
                var next = 0
                for (j in 1..n) if (!used[j]) {
                    val reduced = cost[r-1][j-1] - u[r] - v[j]
                    if (reduced < best[j]) {
                        best[j] = reduced
                        from[j] = col
                    }
                    if (best[j] < delta) {
                        delta = best[j]
                        next = j
                    }
                }
                for (j in 0..n) {
                    if (used[j]) {
                        u[row[j]] += delta
                        v[j] -= delta
                    } else best[j] -= delta
                }
                col = next
            } while (row[col] != 0)
            do {
                val prev = from[col]
                row[col] = row[prev]
                col = prev
            } while (col != 0)
        }
        var worst = 0f
        var sum = 0f
        for (j in 1..n) {
            val d = cost[row[j]-1][j-1]
            worst = max(worst,d)
            sum += d
        }
        return if (worst > 0.205f) REJECT else 0.6f*sum/n + 0.4f*worst
    }

    private fun pathCost(a: Path,b: Path): Float {
        val longest = max(a.length,b.length)
        if (longest < 0.09f) return dist(a.points[N/2],b.points[N/2])
        val difference = abs(a.length-b.length)
        if (difference > max(0.14f,0.37f*longest) || abs(a.gap-b.gap) > 0.37f) return REJECT
        val loop = a.closed && b.closed
        val offset = if (loop) (0 until N-1).minBy { dist(a.points[0],b.points[it]) } else 0
        var best = REJECT
        for (dir in intArrayOf(1,-1)) {
            val start = if (loop) offset else if (dir == 1) 0 else N-1
            if (!loop && max(dist(a.points[0],b.points[start]),dist(a.points.last(),b.points[N-1-start])) > 0.38f) continue
            best = min(best, align(a,b,start,dir,loop))
        }
        return best + 0.07f*difference/max(0.45f,longest)
    }

    // Banded dynamic time warping allows bends to shift while preserving traversal order.
    // Squared displacement penalizes a missing corner more than a little jitter everywhere.
    private fun align(a: Path,b: Path,start: Int,dir: Int,loop: Boolean): Float {
        var prev = FloatArray(N+1) { REJECT }
        var curr = FloatArray(N+1)
        prev[0] = 0f
        for (i in 0 until N) {
            curr.fill(REJECT)
            val p = a.points[i]
            val tangent = a.tangents[i]
            for (j in max(0,i-5)..min(N-1,i+5)) {
                val k = if (loop) (start+dir*j+N-1) % (N-1) else start+dir*j
                val q = b.points[k]
                val t = b.tangents[k]
                val dx = p.x-q.x
                val dy = p.y-q.y
                val dot = ((tangent.x*t.x + tangent.y*t.y)*dir).coerceIn(-1f,1f)
                val step = min(prev[j],min(prev[j+1],curr[j])+0.0008f)
                curr[j+1] = step + dx*dx + dy*dy + 0.014f*(1f-dot)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return sqrt(prev[N]/N)
    }
}

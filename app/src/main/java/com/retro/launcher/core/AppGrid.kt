package com.retro.launcher.core

/** Horizontal coordinates are fractions of the available width. Vertical coordinates are dp. */
object AppGrid {
    data class Slot(val left: Float, val top: Float, val width: Float, val height: Float)

    fun slot(design: HomeDesign, index: Int, count: Int): Slot {
        return when (design) {
            HomeDesign.CINEMA -> Slot(index % 4 / 4f, index / 4 * 77f, 0.25f, 77f)
            HomeDesign.SAIL, HomeDesign.LUNAR, HomeDesign.TRAIL -> {
                val col = index % 5
                val row = index / 5
                val distance = kotlin.math.abs(2 - col)
                val offset = when (design) {
                    HomeDesign.LUNAR -> distance * distance * 9f
                    HomeDesign.TRAIL -> (if (row % 2 == 0) col else 4 - col) * 11f
                    else -> when (col) { 1 -> 0f; 3 -> 30f; else -> 15f }
                }
                val pitch = if (design == HomeDesign.TRAIL) 112f else 74f
                Slot(col / 5f, row * pitch + offset, 0.2f, 66f)
            }
            HomeDesign.GROOVE -> Slot(index % 2 * 0.5f, index / 2 * 48f, 0.5f, 48f)
            HomeDesign.PAPERFOLD -> {
                val even = index / 2 % 2 == 0
                val split = if (even) 0.61f else 0.39f
                if (index % 2 == 0) Slot(0f, index / 2 * 52f, split, 52f)
                else Slot(split, index / 2 * 52f, 1f - split, 52f)
            }
            HomeDesign.PRISM -> {
                val local = index % 7
                val shift = if (local < 4) 0f else 0.125f
                Slot(local % 4 * 0.25f + shift, index / 7 * 128f + if (local < 4) 0f else 64f, 0.25f, 64f)
            }
            HomeDesign.VERSE -> if (index < 4) Slot(index % 2 * 0.5f, index / 2 * 58f, 0.5f, 58f)
                else Slot((index - 4) % 3 / 3f, 128f + (index - 4) / 3 * 48f, 1f / 3f, 48f)
            HomeDesign.GARDEN -> Slot(index % 4 / 4f, index / 4 * 87f + index % 2 * 16f, 0.25f, 87f)
            HomeDesign.PULSE -> Slot(index % 5 / 5f, index / 5 * 61f, 0.2f, 61f)
            HomeDesign.POSTER, HomeDesign.ALMANAC -> Slot(index % 2 * 0.5f, index / 2 * 48f, 0.5f, 48f)
            HomeDesign.DIAL -> when (index) {
                0 -> Slot(0.39f, 0f, 0.22f, 60f)
                1 -> Slot(0.66f, 33f, 0.22f, 60f)
                2 -> Slot(0.78f, 116f, 0.22f, 60f)
                3 -> Slot(0.66f, 199f, 0.22f, 60f)
                4 -> Slot(0.39f, 232f, 0.22f, 60f)
                5 -> Slot(0.12f, 199f, 0.22f, 60f)
                6 -> Slot(0f, 116f, 0.22f, 60f)
                7 -> Slot(0.12f, 33f, 0.22f, 60f)
                else -> Slot(index % 4 * 0.25f, 311f + (index - 8) / 4 * 60f, 0.25f, 60f)
            }
            HomeDesign.MOSAIC -> {
                val group = index / 5
                val local = index % 5
                val y = group * 124f
                val reversed = group % 2 == 1
                if (local == 0) {
                    if (index == count - 1) Slot(0f, y, 1f, 124f)
                    else Slot(if (reversed) 0.5f else 0f, y, 0.5f, 124f)
                } else {
                    val x = if (reversed) 0f else 0.5f
                    Slot(x + (local - 1) % 2 * 0.25f, y + (local - 1) / 2 * 62f, 0.25f, 62f)
                }
            }
            HomeDesign.HONEYCOMB -> {
                val row = index / 9 * 2 + if (index % 9 >= 5) 1 else 0
                val start = index / 9 * 9 + if (row % 2 == 0) 0 else 5
                val n = minOf(count - start, 5 - row % 2)
                Slot((index - start + (5 - n) / 2f) / 5f, row * 66f, 0.2f, 66f)
            }
            HomeDesign.HEADLINERS -> {
                if (index < 3) {
                    val n = minOf(count, 3).toFloat()
                    Slot(index / n, 0f, 1f / n, 94f)
                } else Slot((index - 3) % 5 / 5f, 100f + (index - 3) / 5 * 54f, 0.2f, 54f)
            }
            HomeDesign.TICKETS -> Slot(index % 2 * 0.5f, index / 2 * 51f, 0.5f, 51f)
            HomeDesign.FILES -> Slot(index % 3 / 3f, index / 3 * 52f, 1f / 3f, 52f)
            HomeDesign.TIMELINE -> Slot(index % 2 * 0.5f, index / 2 * 48f + index % 2 * 18f, 0.5f, 48f)
            else -> error("No grid for $design")
        }
    }

    fun height(design: HomeDesign, count: Int): Float {
        if (design == HomeDesign.DIAL && count in 1..8) return 292f
        if (count == 0) return 0f
        // The largest tile spans two rows even when the neighbouring row is incomplete.
        if (design == HomeDesign.MOSAIC) return ((count + 4) / 5) * 124f
        // Staggered rows can finish above their neighbours.
        if (design == HomeDesign.SAIL || design == HomeDesign.LUNAR ||
            design == HomeDesign.TRAIL || design == HomeDesign.GARDEN) {
            val cols = if (design == HomeDesign.GARDEN) 4 else 5
            return ((count - 1) / cols * cols until count).maxOf {
                val cell = slot(design, it, count)
                cell.top + cell.height
            }
        }
        val last = slot(design, count - 1, count)
        return last.top + last.height
    }
}

package com.retro.launcher.core

import com.retro.launcher.core.DrawGestureRecognizer.StrokePt

/** Pen lifts are explicit. A crossbar never contributes a diagonal connecting line. */
internal object LetterSamples {
    private fun tpl(key: String, vararg coords: Float) =
        key to coords.toList().chunked(2).map { StrokePt(it[0], it[1]) }

    fun all(): List<Pair<String, List<List<StrokePt>>>> = buildList {
        for ((key, points) in singleStroke()) add(key to listOf(points))
        fun sample(key: String, vararg strokes: String) {
            add(key to strokes.map { path ->
                path.split(" ").map { xy -> StrokePt(xy[0].digitToInt().toFloat(), xy[1].digitToInt().toFloat()) }
            })
        }
        sample("A", "09 40", "40 89")
        sample("A", "09 40 89", "25 65")
        sample("A", "09 40", "40 89", "25 65")
        sample("B", "00 09", "00 50 71 73 54 04 64 85 87 69 09")
        sample("D", "00 09", "00 51 74 77 59 09")
        sample("E", "00 09", "00 70", "04 54", "09 79")
        sample("E", "70 00 09 79", "04 54")
        sample("F", "70 00 09", "04 54")
        sample("F", "00 09", "00 70", "04 54")
        sample("H", "00 09", "70 79", "04 74")
        sample("I", "00 60", "30 39", "09 69")
        sample("J", "00 80", "60 67 49 29 07")
        sample("K", "00 09", "70 04 79")
        sample("K", "00 09", "70 04", "04 79")
        sample("L", "00 09", "09 79")
        sample("M", "09 00 45 80 89")
        sample("M", "09 00", "00 45 80", "80 89")
        sample("M", "09 00 45", "45 80 89")
        sample("M", "09 10", "10 45", "45 70", "70 89")
        sample("N", "09 00", "00 79 70")
        sample("N", "09 00", "00 79", "79 70")
        sample("O", "40 71 85 78 49 18 05 11 40")
        sample("P", "00 09", "00 51 62 54 04")
        sample("P", "00 09", "00 60 72 65 05")
        sample("Q", "40 71 84 77 48 17 04 11 40", "55 89")
        sample("R", "00 09", "00 60 72 54 04 79")
        sample("R", "09 00 60 72 54 04", "24 79")
        sample("R", "00 09", "00 60 72 54 04", "24 79")
        sample("T", "00 80", "40 49")
        sample("U", "00 06 18 49 78 86 80")
        sample("V", "00 49", "49 80")
        sample("W", "00 29 45 69 80")
        sample("W", "00 29", "29 43", "43 69", "69 80")
        sample("W", "00 29 43", "43 69 80")
        sample("X", "00 89", "80 09")
        sample("Y", "00 45 80", "45 49")
        sample("Y", "00 45", "80 45 49")
        sample("Z", "00 80", "80 09", "09 89")
        sample("Z", "00 80 09 89", "24 64")
    }

    private fun singleStroke(): List<Pair<String, List<StrokePt>>> = listOf(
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
        tpl("C", 0.88f, 0.26f, 0.60f, 0.08f, 0.24f, 0.20f, 0.12f, 0.52f, 0.26f, 0.85f, 0.62f, 0.92f, 0.88f, 0.74f),
        // Serifed I drawn without lifting the pen
        tpl("I", 0.25f, 0.08f, 0.75f, 0.08f, 0.50f, 0.08f, 0.50f, 0.92f, 0.25f, 0.92f, 0.75f, 0.92f),
        tpl("I", 0.20f, 0.10f, 0.80f, 0.10f, 0.50f, 0.10f, 0.50f, 0.90f, 0.80f, 0.90f, 0.20f, 0.90f),
        // Extended lowercase j/i-hook variant (straight down + slight bottom tick + top)
        tpl("I", 0.50f, 0.10f, 0.50f, 0.85f, 0.62f, 0.92f),
        // A
        tpl("A", 0.10f, 0.92f, 0.50f, 0.08f, 0.90f, 0.92f),
        tpl("A", 0.12f, 0.92f, 0.50f, 0.08f, 0.88f, 0.92f, 0.72f, 0.60f, 0.24f, 0.60f),
        // B
        tpl("B", 0.20f, 0.95f, 0.20f, 0.05f, 0.72f, 0.12f, 0.78f, 0.34f, 0.25f, 0.48f, 0.80f, 0.62f, 0.76f, 0.88f, 0.20f, 0.95f),
        // D
        tpl("D", 0.20f, 0.05f, 0.20f, 0.95f, 0.20f, 0.05f, 0.75f, 0.15f, 0.90f, 0.50f, 0.75f, 0.85f, 0.20f, 0.95f),
        tpl("D", 0.22f, 0.95f, 0.22f, 0.05f, 0.75f, 0.18f, 0.88f, 0.52f, 0.72f, 0.88f, 0.22f, 0.95f),
        // E & F
        tpl("E", 0.85f, 0.10f, 0.20f, 0.10f, 0.20f, 0.50f, 0.70f, 0.50f, 0.20f, 0.50f, 0.20f, 0.90f, 0.85f, 0.90f),
        tpl("F", 0.85f, 0.10f, 0.20f, 0.10f, 0.20f, 0.92f, 0.20f, 0.50f, 0.72f, 0.50f),
        // G
        tpl("G", 0.82f, 0.20f, 0.48f, 0.06f, 0.15f, 0.25f, 0.12f, 0.68f, 0.48f, 0.94f, 0.85f, 0.78f, 0.85f, 0.52f, 0.52f, 0.52f),
        // H, J, K, L
        tpl("H", 0.18f, 0.08f, 0.18f, 0.92f, 0.18f, 0.50f, 0.82f, 0.50f, 0.82f, 0.08f, 0.82f, 0.92f),
        tpl("J", 0.75f, 0.08f, 0.75f, 0.72f, 0.55f, 0.92f, 0.25f, 0.85f, 0.18f, 0.65f),
        tpl("K", 0.20f, 0.08f, 0.20f, 0.92f, 0.20f, 0.52f, 0.82f, 0.10f, 0.24f, 0.52f, 0.84f, 0.92f),
        tpl("L", 0.20f, 0.08f, 0.20f, 0.90f, 0.88f, 0.90f),
        // M, N, O
        tpl("M", 0.05f, 0.90f, 0.22f, 0.10f, 0.50f, 0.62f, 0.78f, 0.10f, 0.95f, 0.90f),
        tpl("M", 0.06f, 0.90f, 0.20f, 0.18f, 0.35f, 0.12f, 0.50f, 0.65f, 0.65f, 0.12f, 0.80f, 0.18f, 0.94f, 0.90f),
        tpl("N", 0.15f, 0.90f, 0.15f, 0.10f, 0.85f, 0.90f, 0.85f, 0.10f),
        tpl("O", 0.50f, 0.06f, 0.15f, 0.22f, 0.08f, 0.52f, 0.18f, 0.84f, 0.50f, 0.94f, 0.84f, 0.82f, 0.92f, 0.50f, 0.82f, 0.18f, 0.50f, 0.06f),
        // Q, R, S, T, U, V, X, Y, Z
        tpl("Q", 0.50f, 0.08f, 0.15f, 0.30f, 0.15f, 0.72f, 0.50f, 0.88f, 0.82f, 0.68f, 0.82f, 0.28f, 0.50f, 0.08f, 0.55f, 0.60f, 0.92f, 0.95f),
        tpl("R", 0.22f, 0.95f, 0.22f, 0.06f, 0.74f, 0.10f, 0.82f, 0.32f, 0.25f, 0.50f, 0.85f, 0.95f),
        tpl("S", 0.82f, 0.18f, 0.48f, 0.06f, 0.18f, 0.22f, 0.30f, 0.44f, 0.75f, 0.56f, 0.85f, 0.78f, 0.52f, 0.94f, 0.15f, 0.82f),
        tpl("T", 0.10f, 0.10f, 0.90f, 0.10f, 0.50f, 0.10f, 0.50f, 0.92f),
        tpl("U", 0.15f, 0.10f, 0.18f, 0.74f, 0.50f, 0.92f, 0.82f, 0.74f, 0.85f, 0.10f),
        tpl("V", 0.10f, 0.10f, 0.50f, 0.90f, 0.90f, 0.10f),
        // Trace back to the centre instead of connecting the ends of the two diagonals.
        tpl("X", 0.12f, 0.10f, 0.88f, 0.90f, 0.50f, 0.50f, 0.88f, 0.10f, 0.12f, 0.90f),
        tpl("X", 0.12f, 0.10f, 0.88f, 0.90f, 0.88f, 0.10f, 0.12f, 0.90f),
        tpl("Y", 0.12f, 0.10f, 0.50f, 0.52f, 0.88f, 0.10f, 0.50f, 0.52f, 0.50f, 0.94f),
        tpl("Z", 0.10f, 0.12f, 0.90f, 0.12f, 0.10f, 0.88f, 0.90f, 0.88f),
    )
}

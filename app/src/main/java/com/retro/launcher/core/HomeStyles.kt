package com.retro.launcher.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class HomeStyleSpec(
    val id: String,
    val label: String,
    val note: String,
)

/**
 * Built-in retro monochrome vector/pixel-art backdrops for the Home screen.
 * Automatically adopts the active Theme palette colors and caches rendered full-screen bitmaps
 * so Home draws at < 0.1 ms with zero runtime allocations.
 */
object HomeStyles {

    private val sceneIds = (ThemeCatalog.featuredThemes + ThemeCatalog.studioThemes).mapNotNull { it.pairedBackdropId }.toSet()

    val ALL: List<HomeStyleSpec> = listOf(
        HomeStyleSpec("plain", "Plain", "Clean solid background"),
        HomeStyleSpec("shutter", "Aperture", "Six overlapping shutter blades"),
        HomeStyleSpec("sailing", "Under Sail", "Two sails over rippling water"),
        HomeStyleSpec("trumpet", "Brass Solo", "A jazz trumpet trailing notes"),
        HomeStyleSpec("crane", "Paper Crane", "A folded bird in flight"),
        HomeStyleSpec("gem", "Cut Crystal", "Faceted gemstone and glints"),
        HomeStyleSpec("quill", "Feather", "A curling plume over a line of ink"),
        HomeStyleSpec("sprig", "Botanical", "A pair of leafy branches"),
        HomeStyleSpec("eclipse", "Umbra", "An eclipse with a radiating corona"),
        HomeStyleSpec("camp", "Campsite", "A pitched tent and a campfire"),
        HomeStyleSpec("tunnel", "Light Tunnel", "A twisting square vortex"),
        HomeStyleSpec("saturn", "Ringed Planet", "A tilted ring system and tiny satellites"),
        HomeStyleSpec("transit", "Metro Lines", "Interchanges on a schematic rail map"),
        HomeStyleSpec("tide", "Tidal Lines", "Rolling waves beneath a setting sun"),
        HomeStyleSpec("bloom", "Flower Press", "Layered petals on a curved stem"),
        HomeStyleSpec("runway", "Night Landing", "Runway lights and a vanishing centre line"),
        HomeStyleSpec("pine", "Pine Ridge", "A mountain pass framed by evergreens"),
        HomeStyleSpec("arcade", "Sunlit Arches", "A colonnade of stepped arches"),
        HomeStyleSpec("stereo", "Stereo Stack", "Twin speaker cones and a level meter"),
        HomeStyleSpec("grid", "Grid", "A striped sun over a floor of lines"),
        HomeStyleSpec("skyline", "Skyline", "A city at night"),
        HomeStyleSpec("hills", "Hills", "Rolling hills, low sun"),
        HomeStyleSpec("moon", "Moon", "A full moon over a calm sea"),
        HomeStyleSpec("rays", "Rays", "A rising sun"),
        HomeStyleSpec("cassette", "Cassette", "A tape cassette"),
        HomeStyleSpec("floppy", "Floppy", "A floppy disk"),
        HomeStyleSpec("equaliser", "Equaliser", "A hi-fi level display"),
        HomeStyleSpec("telly", "Telly", "A television test pattern"),
        HomeStyleSpec("cubes", "Cubes", "Stacked cubes"),
        HomeStyleSpec("globe", "Globe", "A wire globe"),
        HomeStyleSpec("radar", "Radar", "Sonar sweep & range rings"),
        HomeStyleSpec("circuit", "Circuit", "PCB traces & microchip"),
        HomeStyleSpec("vinyl", "Turntable", "Vinyl disc & tonearm"),
        HomeStyleSpec("waves", "Oscilloscope", "Layered synth waveforms"),
        HomeStyleSpec("stars", "Starfield", "Cosmic star map & ringed planet"),
        HomeStyleSpec("peaks", "Topography", "Stepped mountain contours"),
        HomeStyleSpec("matrix", "Bitfield", "Falling dot-matrix columns"),
        HomeStyleSpec("compass", "Compass", "Surveyor azimuth dial"),
        HomeStyleSpec("spectrum", "Spectrum LED", "Bottom-up square pixel analyzer blocks"),
        HomeStyleSpec("blocks", "Pixel Blocks", "Floating monochrome pixel mosaic"),
        HomeStyleSpec("checker", "Dither Fade", "Gradual bottom-up dithered checker mesh"),
        HomeStyleSpec("horizon", "Scan Horizon", "Minimal OLED scanline band"),
        HomeStyleSpec("terminal_grid", "Micro Grid", "Fine architectural ledger squares"),
    )

    fun find(id: String?): HomeStyleSpec = if (id == PersonalWallpaper.style.id) PersonalWallpaper.style else ALL.firstOrNull { it.id == id } ?: ALL[0]

    private var cachedBitmap: Bitmap? = null
    private var cachedKey: String = ""

    fun clearCache() {
        cachedBitmap = null
        cachedKey = ""
    }

    private fun backdropColors(strength: Int): Pair<Int, Int> {
        val fracFg = when (strength) {
            0 -> 0.14f
            2 -> 0.34f
            else -> 0.23f
        }
        val fracDim = when (strength) {
            0 -> 0.08f
            2 -> 0.20f
            else -> 0.13f
        }
        return ColorMath.blend(Theme.bg, Theme.fg, fracFg) to
            ColorMath.blend(Theme.bg, Theme.dim, fracDim)
    }

    fun getBackdropBitmap(styleId: String, w: Int, h: Int, strength: Int): Bitmap? {
        if (styleId == "plain" || w <= 0 || h <= 0) return null
        val key = "$styleId|$w|$h|${Theme.bg}|${Theme.fg}|${Theme.dim}|$strength"
        if (key == cachedKey && cachedBitmap != null) return cachedBitmap

        val (lineColor, softColor) = backdropColors(strength)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawArtwork(c, styleId, RectF(0f, h * 0.18f, w.toFloat(), h.toFloat()), lineColor, softColor, isThumb = false)
        cachedBitmap = bmp
        cachedKey = key
        return bmp
    }

    /**
     * Draws a full-screen preview of the active Theme background plus the selected style artwork.
     */
    fun drawPreviewBackdrop(canvas: Canvas, styleId: String, w: Float, h: Float, strength: Int, photo: Bitmap? = null) {
        val bgPaint = Paint().apply {
            style = Paint.Style.FILL
            color = Theme.bg
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)
        if (styleId == "plain" || w <= 0f || h <= 0f) return
        if (photo != null) return PersonalWallpaper.draw(canvas, photo, w, h, strength)
        val (lineColor, softColor) = backdropColors(strength)
        drawArtwork(canvas, styleId, RectF(0f, h * 0.18f, w, h), lineColor, softColor, isThumb = false)
    }

    /**
     * Renders an opaque full-resolution wallpaper Bitmap suitable for Android's Lock Screen
     * (and Home wallpaper) using the current Theme palette and selected style strength.
     */
    fun renderWallpaperBitmap(styleId: String, w: Int, h: Int, strength: Int, photo: Bitmap? = null): Bitmap {
        val safeW = w.coerceAtLeast(320)
        val safeH = h.coerceAtLeast(480)
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        drawPreviewBackdrop(Canvas(bmp), styleId, safeW.toFloat(), safeH.toFloat(), strength, photo)
        return bmp
    }

    fun drawThumbnail(canvas: Canvas, styleId: String, box: RectF, strokePx: Float, palette: ThemeSpec? = null) {
        val fillPaint = Paint().apply {
            style = Paint.Style.FILL
            color = palette?.bg ?: Theme.ink
        }
        val strokePaint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = palette?.fg ?: Theme.fg
        }
        canvas.drawRect(box, fillPaint)
        if (styleId == "plain") {
            strokePaint.color = Theme.dim
            canvas.drawLine(box.left + 6f, box.centerY(), box.right - 6f, box.centerY(), strokePaint)
        } else {
            val inner = RectF(box.left + strokePx, box.top + strokePx, box.right - strokePx, box.bottom - strokePx)
            canvas.save()
            canvas.clipRect(inner)
            drawArtwork(canvas, styleId, inner, palette?.fg ?: Theme.fg, palette?.dim ?: Theme.dim, isThumb = true)
            canvas.restore()
        }
        strokePaint.color = palette?.fg ?: Theme.fg
        canvas.drawRect(box, strokePaint)
    }

    // Fit each illustration into a square so its proportions survive both thumbnails and tall displays.
    private fun drawScene(canvas: Canvas, id: String, bounds: RectF, fg: Int, accent: Int, thumb: Boolean) {
        val unit = min(bounds.width(), bounds.height()) / 100f
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (thumb) 2.4f else 0.64f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = fg
        }
        val soft = Paint(line).apply { color = accent }
        val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val bright = Paint(solid).apply { color = fg }
        canvas.save()
        canvas.clipRect(bounds)
        canvas.translate(bounds.centerX(), bounds.top + bounds.height() * if (thumb) 0.5f else 0.59f)
        canvas.scale(unit, unit)
        canvas.translate(-50f, -50f)
        when (id) {
            "shutter" -> {
                for (radius in listOf(45f, 42f, 35f)) canvas.drawCircle(50f, 50f, radius, line)
                repeat(6) {
                    canvas.drawPath(Path().apply {
                        moveTo(50f, 15f); lineTo(64f, 42f); lineTo(49f, 33f); lineTo(32.5f, 33f)
                        lineTo(22f, 29f); quadTo(34f, 14f, 50f, 15f)
                    }, solid)
                    canvas.drawLine(50f, 15f, 72f, 58f, line)
                    canvas.rotate(60f, 50f, 50f)
                }
                canvas.drawCircle(50f, 50f, 10f, soft)
            }
            "sailing" -> {
                canvas.drawCircle(76f, 24f, 12f, solid)
                canvas.drawLine(46f, 8f, 46f, 68f, line)
                canvas.drawPath(Path().apply {
                    moveTo(43f, 12f); lineTo(43f, 60f); lineTo(12f, 60f); quadTo(28f, 48f, 43f, 12f)
                }, bright)
                canvas.drawPath(Path().apply {
                    moveTo(50f, 21f); lineTo(50f, 62f); lineTo(76f, 62f); close()
                    moveTo(10f, 66f); lineTo(85f, 66f); lineTo(72f, 76f); lineTo(20f, 76f); close()
                }, solid)
                for (i in 0..3) {
                    val y = 79f + i * 5
                    canvas.drawLine(i * 8f, y, 96f - i * 6, y, if (i % 2 == 0) line else soft)
                }
            }
            "trumpet" -> {
                canvas.rotate(-20f, 50f, 50f)
                canvas.drawPath(Path().apply {
                    moveTo(14f, 46f); lineTo(57f, 46f); quadTo(78f, 46f, 84f, 28f)
                    lineTo(84f, 73f); quadTo(75f, 53f, 57f, 53f); lineTo(14f, 53f); close()
                }, solid)
                canvas.drawOval(80f, 28f, 89f, 73f, line)
                canvas.drawRoundRect(17f, 49f, 62f, 68f, 8f, 8f, line)
                for (x in listOf(30f, 40f, 50f)) {
                    canvas.drawRect(x - 2f, 39f, x + 2f, 73f, bright)
                    canvas.drawLine(x - 3f, 38f, x + 3f, 38f, line)
                }
                canvas.drawRect(9f, 44f, 14f, 55f, bright)
                for (x in listOf(25f, 54f)) {
                    canvas.drawOval(x - 7, 19f, x, 24f, solid)
                    canvas.drawLine(x, 22f, x, 10f, soft)
                }
                canvas.drawLine(25f, 10f, 54f, 10f, soft)
            }
            "crane" -> {
                fun fold(a: Float, b: Float, x: Float, y: Float, m: Float, n: Float, paint: Paint) {
                    canvas.drawPath(Path().apply { moveTo(a,b); lineTo(x,y); lineTo(m,n); close() }, paint)
                }
                fold(12f, 28f, 42f, 68f, 33f, 66f, bright)
                fold(12f, 28f, 2f, 41f, 17f, 35f, solid)
                fold(48f, 63f, 31f, 6f, 69f, 52f, solid)
                fold(34f, 67f, 47f, 49f, 79f, 61f, bright)
                fold(55f, 68f, 99f, 33f, 78f, 62f, solid)
                fold(34f, 67f, 78f, 62f, 54f, 87f, solid)
                fold(34f, 67f, 54f, 87f, 70f, 97f, bright)
                canvas.drawLine(34f, 67f, 78f, 62f, line)
            }
            "gem" -> {
                val outline = Path().apply {
                    moveTo(5f, 38f); lineTo(24f, 16f); lineTo(76f, 16f); lineTo(95f, 38f)
                    lineTo(50f, 89f); close()
                }
                canvas.drawPath(outline, solid)
                canvas.drawPath(outline, line)
                canvas.drawPath(Path().apply {
                    moveTo(5f, 38f); lineTo(95f, 38f)
                    moveTo(24f, 16f); lineTo(32f, 38f); lineTo(50f, 89f); lineTo(68f, 38f)
                    lineTo(76f, 16f); moveTo(32f, 38f); lineTo(50f, 16f); lineTo(68f, 38f)
                }, line)
                for ((x,y) in listOf(15f to 69f, 88f to 9f, 79f to 80f)) {
                    canvas.drawLine(x - 4, y, x + 4, y, line)
                    canvas.drawLine(x, y - 7, x, y + 7, line)
                }
            }
            "quill" -> {
                canvas.drawPath(Path().apply {
                    moveTo(26f, 73f); cubicTo(30f, 26f, 50f, 12f, 86f, 5f)
                    quadTo(82f, 36f, 62f, 46f); lineTo(74f, 43f); quadTo(62f, 62f, 26f, 73f)
                }, solid)
                canvas.drawPath(Path().apply {
                    moveTo(75f, 17f); quadTo(36f, 50f, 18f, 89f)
                    cubicTo(55f, 70f, 60f, 101f, 96f, 80f)
                }, line)
                for (i in 0..4) {
                    val x = 34f + i * 7
                    val y = 61f - i * 8
                    canvas.drawLine(x, y, x + 12, y - 3, line)
                    canvas.drawLine(x, y, x + 2, y - 15, line)
                }
            }
            "sprig" -> {
                repeat(2) { branch ->
                    canvas.save()
                    canvas.translate(50f, 96f)
                    canvas.rotate(if (branch == 0) -26f else 24f)
                    if (branch == 1) canvas.scale(0.8f, 0.8f)
                    canvas.drawLine(0f, 0f, 0f, -87f, line)
                    for (i in 0..7) {
                        canvas.save()
                        canvas.translate(0f, -10f - i * 9)
                        canvas.rotate(if (i % 2 == 0) -48f else 48f)
                        canvas.drawOval(-5f, -23f, 5f, 0f, if ((i + branch) % 3 == 0) bright else solid)
                        canvas.restore()
                    }
                    canvas.restore()
                }
            }
            "eclipse" -> {
                val n = if (thumb) 24 else 96
                repeat(n) { i ->
                    canvas.drawLine(50f, 18f, 50f, if (i % 4 == 0) 1f else 9f, if (i % 3 == 0) line else soft)
                    canvas.rotate(360f / n, 50f, 50f)
                }
                canvas.drawCircle(50f, 50f, 29f, line)
                canvas.drawArc(21f, 21f, 79f, 79f, 195f, 100f, false, Paint(line).apply { strokeWidth = 4f })
                canvas.drawCircle(29.5f, 29.5f, 5f, bright)
            }
            "camp" -> {
                canvas.drawPath(Path().apply {
                    moveTo(1f, 78f); lineTo(29f, 29f); lineTo(58f, 78f); close()
                    moveTo(29f, 29f); lineTo(54f, 27f); lineTo(78f, 65f); lineTo(58f, 78f)
                }, line)
                canvas.drawPath(Path().apply {
                    moveTo(12f, 78f); lineTo(29f, 44f); lineTo(45f, 78f); close()
                    moveTo(35f, 32f); lineTo(52f, 31f); lineTo(73f, 64f); lineTo(59f, 72f); close()
                }, solid)
                canvas.drawLine(0f, 83f, 98f, 83f, soft)
                canvas.drawPath(Path().apply {
                    moveTo(82f, 78f); quadTo(72f, 74f, 86f, 53f); quadTo(101f, 81f, 82f, 78f)
                }, bright)
                canvas.drawCircle(69f, 12f, 8f, solid)
                for (x in listOf(13f, 37f, 89f)) canvas.drawCircle(x, x / 5f + 9f, 1.4f, bright)
            }
            "tunnel" -> {
                val count = if (thumb) 7 else 20
                repeat(count) { i ->
                    val side = 47f * (1f - i.toFloat() / count)
                    canvas.drawRect(50f - side, 50f - side, 50f + side, 50f + side, if (i % 3 == 0) line else soft)
                    canvas.rotate(9f, 50f, 50f)
                }
            }
            "saturn" -> {
                canvas.rotate(-24f, 50f, 50f)
                canvas.drawCircle(50f, 50f, 26f, solid)
                canvas.save()
                canvas.clipPath(Path().apply { addCircle(50f, 50f, 26f, Path.Direction.CW) })
                for (y in 29..73 step if (thumb) 10 else 5) {
                    canvas.drawArc(19f, y - 10f, 81f, y + 3f, 0f, 180f, false, line)
                }
                canvas.restore()
                for (radius in listOf(41f, 46f)) {
                    canvas.drawArc(50f - radius, 40f, 50f + radius, 60f, -53f, 286f, false, line)
                }
                canvas.drawCircle(50f, 50f, 26f, line)
                canvas.drawCircle(32f, 10f, 3.5f, bright)
                canvas.drawCircle(70f, 83f, 2f, bright)
                canvas.drawCircle(83f, 27f, 1.4f, solid)
            }
            "transit" -> {
                line.strokeWidth *= 2f
                soft.strokeWidth *= 2f
                canvas.drawPath(Path().apply {
                    moveTo(-5f, 80f); lineTo(22f, 80f); lineTo(68f, 34f); lineTo(68f, 0f)
                    moveTo(32f, 90f); lineTo(32f, 37f); lineTo(52f, 17f); lineTo(105f, 17f)
                }, soft)
                canvas.drawPath(Path().apply {
                    moveTo(5f, 5f); lineTo(5f, 24f); lineTo(42f, 61f); lineTo(74f, 61f)
                    lineTo(90f, 77f); lineTo(90f, 99f)
                    moveTo(5f, 24f); lineTo(32f, 24f); lineTo(58f, 50f); lineTo(105f, 50f)
                }, line)
                for ((x,y) in listOf(5f to 24f, 32f to 51f, 41.5f to 61f, 68f to 17f, 90f to 77f)) {
                    canvas.drawCircle(x, y, 4f, bright)
                    canvas.drawCircle(x, y, 2f, solid)
                }
            }
            "tide" -> {
                canvas.drawCircle(62f, 33f, 16f, solid)
                for (i in 0 until if (thumb) 5 else 13) {
                    val y = 52f + i * (if (thumb) 9f else 3.7f)
                    val offset = i * 1.7f
                    canvas.drawPath(Path().apply {
                        moveTo(-20f, y)
                        cubicTo(15f + offset, y + 14f, 18f + offset, y - 20f, 49f + offset, y - 5f)
                        cubicTo(80f + offset, y + 9f, 90f, y - 6f, 130f, y - 2f)
                    }, if (i % 3 == 0) line else soft)
                }
                canvas.drawLine(12f, 26f, 37f, 26f, line)
                canvas.drawLine(24f, 31f, 43f, 31f, line)
            }
            "bloom" -> {
                canvas.drawPath(Path().apply {
                    moveTo(48f, 36f); cubicTo(30f, 62f, 69f, 75f, 48f, 105f)
                    moveTo(52f, 76f); quadTo(60f, 54f, 88f, 57f); quadTo(73f, 79f, 52f, 76f)
                    moveTo(54f, 88f); quadTo(28f, 88f, 13f, 65f); quadTo(43f, 65f, 54f, 88f)
                }, line)
                repeat(8) {
                    canvas.drawOval(37f, 4f, 59f, 37f, solid)
                    canvas.drawOval(37f, 4f, 59f, 37f, line)
                    canvas.rotate(45f, 48f, 36f)
                }
                canvas.drawCircle(48f, 36f, 10f, bright)
                canvas.drawCircle(48f, 36f, 5f, solid)
            }
            "runway" -> {
                canvas.drawLine(0f, 35f, 100f, 35f, soft)
                for (side in listOf(-1f, 1f)) {
                    canvas.drawLine(50f + side * 4f, 35f, 50f + side * 41f, 105f, line)
                    for (i in 1..8) {
                        val d = i * i.toFloat()
                        canvas.drawCircle(50f + side * (6f + d * 0.65f), 35f + d, 0.6f + d / 32f, solid)
                    }
                    canvas.drawLine(50f + side * 6f, 20f, 50f + side * 18f, 16f, line)
                }
                canvas.drawCircle(50f, 20f, 3f, line)
                for (i in 1..5) {
                    val y = 35f + i * i * 2.2f
                    canvas.drawRect(50f - i * 0.35f, y, 50f + i * 0.35f, y + i * 2f, bright)
                }
            }
            "pine" -> {
                canvas.drawCircle(66f, 22f, 12f, solid)
                canvas.drawPath(Path().apply {
                    moveTo(0f, 62f); lineTo(35f, 19f); lineTo(63f, 56f); lineTo(81f, 36f); lineTo(100f, 61f)
                    moveTo(24f, 33f); lineTo(33f, 30f); lineTo(38f, 36f); lineTo(41f, 27f)
                }, line)
                for (i in 0..10) {
                    val x = i * 10f
                    val y = 70f - kotlin.math.abs(i - 5) * 6f + (i % 2) * 9f
                    val paint = if (i % 2 == 0) solid else bright
                    repeat(3) { level ->
                        val half = 4f + level * 2f
                        val top = y + level * 6f
                        canvas.drawPath(Path().apply {
                            moveTo(x, top); lineTo(x - half, top + 13f); lineTo(x + half, top + 13f); close()
                        }, paint)
                    }
                    canvas.drawRect(x - 0.8f, y + 24f, x + 0.8f, 102f, paint)
                }
            }
            "arcade" -> {
                for (i in 0..4) {
                    val radius = 44f - i * 7f
                    val y = 48f + i * 5f
                    val base = 95f - i * 4f
                    canvas.drawPath(Path().apply {
                        moveTo(50f - radius, base); lineTo(50f - radius, y)
                        arcTo(RectF(50f - radius, y - radius, 50f + radius, y + radius), 180f, 180f)
                        lineTo(50f + radius, base); close()
                    }, if (i % 2 == 0) line else soft)
                }
                canvas.drawCircle(50f, 66f, 6f, solid)
            }
            "stereo" -> {
                canvas.drawRoundRect(3f, 22f, 97f, 78f, 4f, 4f, line)
                canvas.drawRect(23f, 13f, 77f, 22f, soft)
                for (x in listOf(25f, 75f)) {
                    canvas.drawCircle(x, 54f, 18f, line)
                    canvas.drawCircle(x, 54f, 14f, solid)
                    canvas.drawCircle(x, 54f, 6f, bright)
                    canvas.drawLine(x - 14f, 29f, x + 14f, 29f, soft)
                }
                repeat(7) { i ->
                    canvas.drawRect(46f, 37f + i * 5f, 54f, 40f + i * 5f, if (i < 2) solid else bright)
                }
            }
        }
        canvas.restore()
    }

    private fun drawArtwork(
        canvas: Canvas,
        id: String,
        r: RectF,
        fgCol: Int,
        dimCol: Int,
        isThumb: Boolean,
    ) {
        val w = r.width()
        val h = r.height()
        if (w <= 0f || h <= 0f) return
        if (id in sceneIds) {
            drawScene(canvas, id, r, fgCol, dimCol, isThumb)
            return
        }
        val sw = if (isThumb) Theme.dp(1.2f) else Theme.dp(1.8f)

        val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = fgCol }
        val pSoft = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = dimCol }
        val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; color = fgCol }
        val pSoftStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; color = dimCol }

        when (id) {
            "grid" -> {
                val horizonY = r.top + h * 0.56f
                val sunR = min(w, h) * 0.25f
                val sunCx = r.centerX()
                val sunCy = horizonY - sunR * 0.28f
                canvas.save()
                canvas.clipRect(r.left, r.top, r.right, horizonY)
                // Striped sun
                val stripeCount = 6
                val step = (sunR * 2f) / stripeCount
                for (i in 0 until stripeCount) {
                    val sy = (sunCy - sunR) + i * step
                    val gapRatio = 0.18f + (i / stripeCount.toFloat()) * 0.35f
                    canvas.save()
                    canvas.clipRect(r.left, sy, r.right, sy + step * (1f - gapRatio))
                    canvas.drawCircle(sunCx, sunCy, sunR, pSoft)
                    canvas.restore()
                }
                canvas.restore()
                // Horizon line
                canvas.drawLine(r.left, horizonY, r.right, horizonY, pStroke)
                // Perspective floor grid lines
                val rows = 7
                for (i in 1..rows) {
                    val t = (i / rows.toFloat())
                    val ly = horizonY + (r.bottom - horizonY) * (t * t)
                    canvas.drawLine(r.left, ly, r.right, ly, pSoftStroke)
                }
                val rays = 8
                for (i in -rays..rays) {
                    val bx = sunCx + i * (w * 0.14f)
                    val tx = sunCx + i * (w * 0.04f)
                    canvas.drawLine(tx, horizonY, bx, r.bottom, pSoftStroke)
                }
            }

            "skyline" -> {
                val heights = floatArrayOf(0.45f, 0.72f, 0.38f, 0.85f, 0.52f, 0.78f, 0.60f, 0.90f, 0.48f, 0.68f, 0.42f)
                val bw = w / heights.size
                val base = r.bottom
                val winPaint = Paint().apply { style = Paint.Style.FILL; color = if (isThumb) fgCol else Theme.bg }
                for (i in heights.indices) {
                    val left = r.left + i * bw
                    val bh = h * heights[i] * 0.75f
                    val top = base - bh
                    canvas.drawRect(left + 1f, top, left + bw - 1f, base, pSoft)
                    canvas.drawRect(left + 1f, top, left + bw - 1f, base, pStroke)
                    val wCols = 2
                    val wRows = (bh / (bw * 0.42f)).toInt().coerceIn(2, 10)
                    val ww = (bw * 0.20f).coerceAtLeast(1.5f)
                    for (wr in 1 until wRows) {
                        for (wc in 0 until wCols) {
                            if ((i + wr * 3 + wc) % 3 != 0) {
                                val wx = left + bw * (0.24f + wc * 0.36f)
                                val wy = top + wr * (bw * 0.36f)
                                if (wy + ww < base - 2f) {
                                    canvas.drawRect(wx, wy, wx + ww, wy + ww, winPaint)
                                }
                            }
                        }
                    }
                }
            }

            "hills" -> {
                val sunR = min(w, h) * 0.16f
                canvas.drawCircle(r.left + w * 0.68f, r.top + h * 0.34f, sunR, pSoft)
                val hill1 = Path().apply {
                    moveTo(r.left, r.bottom)
                    lineTo(r.left, r.top + h * 0.62f)
                    quadTo(r.left + w * 0.30f, r.top + h * 0.40f, r.left + w * 0.62f, r.top + h * 0.64f)
                    quadTo(r.left + w * 0.84f, r.top + h * 0.76f, r.right, r.top + h * 0.58f)
                    lineTo(r.right, r.bottom)
                    close()
                }
                canvas.drawPath(hill1, pSoft)
                canvas.drawPath(hill1, pStroke)
                val hill2 = Path().apply {
                    moveTo(r.left, r.bottom)
                    lineTo(r.left, r.top + h * 0.76f)
                    quadTo(r.left + w * 0.48f, r.top + h * 0.56f, r.right, r.top + h * 0.74f)
                    lineTo(r.right, r.bottom)
                    close()
                }
                canvas.drawPath(hill2, pFill)
            }

            "moon" -> {
                val seaY = r.top + h * 0.62f
                val moonR = min(w, h) * 0.22f
                val moonCx = r.centerX()
                val moonCy = r.top + h * 0.34f
                canvas.drawCircle(moonCx, moonCy, moonR, pSoft)
                canvas.drawCircle(moonCx, moonCy, moonR, pStroke)
                // Craters / dither shade
                canvas.drawCircle(moonCx - moonR * 0.3f, moonCy - moonR * 0.2f, moonR * 0.18f, pFill)
                canvas.drawCircle(moonCx + moonR * 0.24f, moonCy + moonR * 0.22f, moonR * 0.12f, pFill)

                canvas.drawLine(r.left, seaY, r.right, seaY, pStroke)
                val bars = 6
                for (i in 0 until bars) {
                    val y = seaY + (i + 1) * ((r.bottom - seaY) / (bars + 1))
                    val span = w * (0.34f - i * 0.045f).coerceAtLeast(0.08f)
                    canvas.drawLine(moonCx - span, y, moonCx + span, y, pStroke)
                }
            }

            "rays" -> {
                val cx = r.centerX()
                val cy = r.bottom
                val rad = maxOf(w, h) * 1.15f
                val wedges = 11
                val path = Path()
                for (i in 0 until wedges) {
                    val a1 = Math.toRadians(180.0 + (i * 180.0 / wedges))
                    val a2 = Math.toRadians(180.0 + ((i + 0.5) * 180.0 / wedges))
                    path.reset()
                    path.moveTo(cx, cy)
                    path.lineTo(cx + (cos(a1) * rad).toFloat(), cy + (sin(a1) * rad).toFloat())
                    path.lineTo(cx + (cos(a2) * rad).toFloat(), cy + (sin(a2) * rad).toFloat())
                    path.close()
                    canvas.drawPath(path, pSoft)
                }
                canvas.drawCircle(cx, cy, min(w, h) * 0.18f, pFill)
            }

            "cassette" -> {
                val cw = w * 0.72f
                val ch = cw * 0.62f
                val cl = r.centerX() - cw * 0.5f
                val ct = r.centerY() - ch * 0.5f
                val cr = cl + cw
                val cb = ct + ch
                canvas.drawRect(cl, ct, cr, cb, pSoft)
                canvas.drawRect(cl, ct, cr, cb, pStroke)
                // Inner label rectangle
                val il = cl + cw * 0.10f
                val it = ct + ch * 0.14f
                val ir = cr - cw * 0.10f
                val ib = ct + ch * 0.66f
                canvas.drawRect(il, it, ir, ib, pStroke)
                // Twin reels
                val reelY = (it + ib) * 0.5f + ch * 0.04f
                val reelR = ch * 0.13f
                canvas.drawCircle(cl + cw * 0.30f, reelY, reelR, pStroke)
                canvas.drawCircle(cl + cw * 0.70f, reelY, reelR, pStroke)
                // Window strip between reels
                canvas.drawRect(cl + cw * 0.41f, reelY - reelR * 0.6f, cl + cw * 0.59f, reelY + reelR * 0.6f, pFill)
                // Bottom trapezoid
                val trap = Path().apply {
                    moveTo(cl + cw * 0.22f, cb)
                    lineTo(cl + cw * 0.28f, cb - ch * 0.20f)
                    lineTo(cr - cw * 0.28f, cb - ch * 0.20f)
                    lineTo(cr - cw * 0.22f, cb)
                    close()
                }
                canvas.drawPath(trap, pStroke)
            }

            "floppy" -> {
                val sz = min(w, h) * 0.68f
                val fl = r.centerX() - sz * 0.5f
                val ft = r.centerY() - sz * 0.5f
                val fr = fl + sz
                val fb = ft + sz
                val bevel = sz * 0.14f
                val body = Path().apply {
                    moveTo(fl, ft)
                    lineTo(fr - bevel, ft)
                    lineTo(fr, ft + bevel)
                    lineTo(fr, fb)
                    lineTo(fl, fb)
                    close()
                }
                canvas.drawPath(body, pSoft)
                canvas.drawPath(body, pStroke)
                // Metal shutter top
                val shL = fl + sz * 0.24f
                val shR = fr - sz * 0.18f
                val shB = ft + sz * 0.34f
                canvas.drawRect(shL, ft, shR, shB, pStroke)
                canvas.drawRect(shR - sz * 0.16f, ft + sz * 0.06f, shR - sz * 0.05f, shB - sz * 0.06f, pFill)
                // Bottom label box
                val lblL = fl + sz * 0.14f
                val lblR = fr - sz * 0.14f
                val lblT = ft + sz * 0.48f
                canvas.drawRect(lblL, lblT, lblR, fb, pStroke)
                canvas.drawLine(lblL + sz * 0.08f, lblT + sz * 0.18f, lblR - sz * 0.08f, lblT + sz * 0.18f, pSoftStroke)
                canvas.drawLine(lblL + sz * 0.08f, lblT + sz * 0.32f, lblR - sz * 0.08f, lblT + sz * 0.32f, pSoftStroke)
            }

            "equaliser" -> {
                val cols = 9
                val levels = intArrayOf(3, 5, 8, 6, 9, 5, 7, 4, 2)
                val pad = w * 0.14f
                val gap = (w - pad * 2f) * 0.03f
                val cw = ((w - pad * 2f) - gap * (cols - 1)) / cols
                val segGap = h * 0.025f
                val segH = (h * 0.68f - segGap * 8f) / 9f
                val bot = r.bottom - h * 0.14f
                for (c in 0 until cols) {
                    val l = r.left + pad + c * (cw + gap)
                    for (s in 0 until levels[c]) {
                        val b = bot - s * (segH + segGap)
                        canvas.drawRect(l, b - segH, l + cw, b, pFill)
                    }
                }
            }

            "telly" -> {
                val tw = w * 0.68f
                val th = tw * 0.72f
                val tl = r.centerX() - tw * 0.5f
                val tt = r.centerY() - th * 0.42f
                // Antennas
                canvas.drawLine(r.centerX(), tt, r.centerX() - tw * 0.22f, tt - th * 0.26f, pStroke)
                canvas.drawLine(r.centerX(), tt, r.centerX() + tw * 0.22f, tt - th * 0.26f, pStroke)
                canvas.drawRect(tl, tt, tl + tw, tt + th, pSoft)
                canvas.drawRect(tl, tt, tl + tw, tt + th, pStroke)
                val scL = tl + tw * 0.08f
                val scT = tt + th * 0.10f
                val scR = tl + tw * 0.76f
                val scB = tt + th * 0.88f
                canvas.drawRect(scL, scT, scR, scB, pStroke)
                val stripes = 5
                val stW = (scR - scL) / stripes
                for (i in 0 until stripes) {
                    if (i % 2 == 0) {
                        canvas.drawRect(scL + i * stW, scT, scL + (i + 1) * stW, scB * 0.78f + scT * 0.22f, pFill)
                    }
                }
                // Knobs on right bezel
                val kx = (scR + tl + tw) * 0.5f
                canvas.drawCircle(kx, tt + th * 0.30f, tw * 0.055f, pFill)
                canvas.drawCircle(kx, tt + th * 0.52f, tw * 0.055f, pFill)
            }

            "cubes" -> {
                val stepX = (w / 5f).coerceAtLeast(10f)
                val stepY = stepX * 0.65f
                val cols = (w / stepX).roundToInt() + 2
                val rows = (h / stepY).roundToInt() + 2
                for (row in 0 until rows) {
                    val offset = if (row % 2 == 0) 0f else stepX * 0.5f
                    for (col in -1 until cols) {
                        val cx = r.left + col * stepX + offset
                        val cy = r.top + row * stepY
                        val p = Path().apply {
                            moveTo(cx, cy - stepY * 0.5f)
                            lineTo(cx + stepX * 0.5f, cy)
                            lineTo(cx, cy + stepY * 0.5f)
                            lineTo(cx - stepX * 0.5f, cy)
                            close()
                        }
                        canvas.drawPath(p, pSoft)
                        canvas.drawPath(p, pSoftStroke)
                    }
                }
            }

            "globe" -> {
                val rad = min(w, h) * 0.34f
                val cx = r.centerX()
                val cy = r.centerY()
                canvas.drawCircle(cx, cy, rad, pSoft)
                canvas.drawCircle(cx, cy, rad, pStroke)
                canvas.drawLine(cx - rad, cy, cx + rad, cy, pStroke)
                canvas.drawLine(cx, cy - rad, cx, cy + rad, pStroke)
                // Latitude lines
                canvas.drawOval(RectF(cx - rad * 0.85f, cy - rad * 0.45f, cx + rad * 0.85f, cy + rad * 0.45f), pSoftStroke)
                // Longitude ellipses
                canvas.drawOval(RectF(cx - rad * 0.48f, cy - rad, cx + rad * 0.48f, cy + rad), pStroke)
            }

            "radar" -> {
                val cx = r.centerX()
                val cy = r.centerY()
                val maxR = min(w, h) * 0.42f
                // Sweep sector
                canvas.drawArc(RectF(cx - maxR, cy - maxR, cx + maxR, cy + maxR), -68f, 48f, true, pSoft)
                // Range rings
                for (ring in 1..4) {
                    val rr = maxR * (ring / 4f)
                    canvas.drawCircle(cx, cy, rr, if (ring == 4) pStroke else pSoftStroke)
                }
                // Crosshairs & diagonals
                canvas.drawLine(cx - maxR, cy, cx + maxR, cy, pSoftStroke)
                canvas.drawLine(cx, cy - maxR, cx, cy + maxR, pSoftStroke)
                val diag = maxR * 0.707f
                canvas.drawLine(cx - diag, cy - diag, cx + diag, cy + diag, pSoftStroke)
                canvas.drawLine(cx - diag, cy + diag, cx + diag, cy - diag, pSoftStroke)
                // Blips
                val dotR = (maxR * 0.045f).coerceAtLeast(1.8f)
                canvas.drawCircle(cx + maxR * 0.34f, cy - maxR * 0.46f, dotR, pFill)
                canvas.drawCircle(cx - maxR * 0.52f, cy + maxR * 0.18f, dotR * 0.85f, pFill)
                canvas.drawCircle(cx + maxR * 0.18f, cy + maxR * 0.62f, dotR * 0.75f, pStroke)
            }

            "circuit" -> {
                val cx = r.centerX()
                val cy = r.centerY()
                val chipSz = min(w, h) * 0.24f
                val cl = cx - chipSz * 0.5f
                val ct = cy - chipSz * 0.5f
                val cr = cx + chipSz * 0.5f
                val cb = cy + chipSz * 0.5f
                canvas.drawRect(cl, ct, cr, cb, pSoft)
                canvas.drawRect(cl, ct, cr, cb, pStroke)
                canvas.drawCircle(cl + chipSz * 0.2f, ct + chipSz * 0.2f, chipSz * 0.08f, pFill)

                val padR = (min(w, h) * 0.025f).coerceAtLeast(1.6f)
                val pins = 4
                for (i in 0 until pins) {
                    val frac = (i + 0.5f) / pins
                    val px = cl + chipSz * frac
                    val py = ct + chipSz * frac
                    val off = (i - 1.5f) * w * 0.12f
                    // Top & bottom traces
                    val topMid = ct - h * (0.09f + (i % 2) * 0.05f)
                    val topPath = Path().apply {
                        moveTo(px, ct)
                        lineTo(px, topMid)
                        lineTo(px + off, topMid - h * 0.09f)
                        lineTo(px + off, r.top + h * 0.08f)
                    }
                    canvas.drawPath(topPath, pSoftStroke)
                    canvas.drawCircle(px + off, r.top + h * 0.08f, padR, pStroke)

                    val botMid = cb + h * (0.09f + ((i + 1) % 2) * 0.05f)
                    val botPath = Path().apply {
                        moveTo(px, cb)
                        lineTo(px, botMid)
                        lineTo(px + off, botMid + h * 0.09f)
                        lineTo(px + off, r.bottom - h * 0.08f)
                    }
                    canvas.drawPath(botPath, pSoftStroke)
                    canvas.drawCircle(px + off, r.bottom - h * 0.08f, padR, pFill)

                    // Side traces
                    val lx = cl - w * (0.10f + (i % 2) * 0.06f)
                    canvas.drawLine(cl, py, lx, py, pSoftStroke)
                    canvas.drawCircle(lx, py, padR, pFill)

                    val rx = cr + w * (0.10f + ((i + 1) % 2) * 0.06f)
                    canvas.drawLine(cr, py, rx, py, pSoftStroke)
                    canvas.drawCircle(rx, py, padR, pStroke)
                }
            }

            "vinyl" -> {
                val discR = min(w, h) * 0.36f
                val cx = r.centerX() - w * 0.04f
                val cy = r.centerY()
                canvas.drawCircle(cx, cy, discR, pSoft)
                canvas.drawCircle(cx, cy, discR, pStroke)
                for (g in 1..4) {
                    canvas.drawCircle(cx, cy, discR * (0.38f + g * 0.13f), pSoftStroke)
                }
                canvas.drawCircle(cx, cy, discR * 0.30f, pFill)
                canvas.drawCircle(cx, cy, discR * 0.06f, pSoft)
                // Tonearm anchored top-right
                val pivotX = r.right - w * 0.14f
                val pivotY = r.top + h * 0.22f
                canvas.drawCircle(pivotX, pivotY, discR * 0.12f, pStroke)
                val elbowX = pivotX - w * 0.04f
                val elbowY = cy + discR * 0.08f
                val headX = cx + discR * 0.44f
                val headY = cy + discR * 0.26f
                canvas.drawLine(pivotX, pivotY, elbowX, elbowY, pStroke)
                canvas.drawLine(elbowX, elbowY, headX, headY, pStroke)
                canvas.drawRect(headX - discR * 0.08f, headY - discR * 0.04f, headX + discR * 0.04f, headY + discR * 0.05f, pFill)
            }

            "waves" -> {
                val lines = 7
                val stepY = h * 0.72f / lines
                val baseStart = r.top + h * 0.18f
                val wavePath = Path()
                val segs = 36
                for (l in 0 until lines) {
                    val baseY = baseStart + l * stepY
                    val amp = h * (0.045f + (l % 3) * 0.015f)
                    val freq = 1.6f + l * 0.28f
                    val phase = l * 0.85f
                    wavePath.reset()
                    for (s in 0..segs) {
                        val t = s / segs.toFloat()
                        val px = r.left + w * t
                        val py = baseY + sin(t * freq * Math.PI * 2.0 + phase).toFloat() * amp
                        if (s == 0) wavePath.moveTo(px, py) else wavePath.lineTo(px, py)
                    }
                    canvas.drawPath(wavePath, if (l % 2 == 0) pStroke else pSoftStroke)
                }
            }

            "stars" -> {
                // Cosmic constellation field + ringed planet
                val px = r.left + w * 0.68f
                val py = r.top + h * 0.34f
                val pr = min(w, h) * 0.12f
                canvas.drawCircle(px, py, pr, pSoft)
                canvas.drawCircle(px, py, pr, pStroke)
                canvas.save()
                canvas.rotate(-22f, px, py)
                canvas.drawOval(RectF(px - pr * 2.1f, py - pr * 0.42f, px + pr * 2.1f, py + pr * 0.42f), pStroke)
                canvas.restore()

                val pts = arrayOf(
                    0.18f to 0.24f, 0.32f to 0.18f, 0.42f to 0.32f, 0.26f to 0.44f,
                    0.16f to 0.64f, 0.38f to 0.72f, 0.56f to 0.62f, 0.78f to 0.74f,
                    0.84f to 0.52f, 0.52f to 0.18f, 0.22f to 0.84f, 0.66f to 0.86f,
                )
                // Constellation edges
                val edges = arrayOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 4 to 5, 5 to 6, 6 to 7, 7 to 8)
                for ((a, b) in edges) {
                    canvas.drawLine(
                        r.left + w * pts[a].first, r.top + h * pts[a].second,
                        r.left + w * pts[b].first, r.top + h * pts[b].second,
                        pSoftStroke,
                    )
                }
                for (i in pts.indices) {
                    val sx = r.left + w * pts[i].first
                    val sy = r.top + h * pts[i].second
                    val sr = if (i % 3 == 0) min(w, h) * 0.025f else min(w, h) * 0.014f
                    if (i % 3 == 0) {
                        canvas.drawLine(sx - sr, sy, sx + sr, sy, pStroke)
                        canvas.drawLine(sx, sy - sr, sx, sy + sr, pStroke)
                    } else {
                        canvas.drawCircle(sx, sy, sr, pFill)
                    }
                }
            }

            "peaks" -> {
                val layers = 5
                val path = Path()
                for (l in 0 until layers) {
                    val baseY = r.top + h * (0.34f + l * 0.13f)
                    val amp = h * (0.09f - l * 0.01f)
                    path.reset()
                    path.moveTo(r.left, r.bottom)
                    path.lineTo(r.left, baseY)
                    val cols = 6
                    for (c in 1..cols) {
                        val t = c / cols.toFloat()
                        val px = r.left + w * t
                        val hShift = (((c * 3 + l * 5) % 7) - 3) / 3f
                        val py = baseY + hShift * amp
                        path.lineTo(px, py)
                    }
                    path.lineTo(r.right, r.bottom)
                    path.close()
                    canvas.drawPath(path, pSoft)
                    canvas.drawPath(path, if (l >= 3) pStroke else pSoftStroke)
                }
            }

            "matrix" -> {
                val cols = if (isThumb) 6 else 10
                val cw = w / cols
                val block = (cw * 0.48f).coerceAtLeast(2f)
                val stepY = block * 1.45f
                val rows = (h / stepY).roundToInt().coerceIn(4, 28)
                for (c in 0 until cols) {
                    val x = r.left + c * cw + (cw - block) * 0.5f
                    val startRow = (c * 3) % 5
                    val len = 3 + (c * 5) % (rows - 2).coerceAtLeast(2)
                    for (row in startRow until minOf(rows, startRow + len)) {
                        val y = r.top + row * stepY
                        val p = if (row == startRow + len - 1) pFill else pSoft
                        canvas.drawRect(x, y, x + block, y + block, p)
                    }
                }
            }

            "compass" -> {
                val cx = r.centerX()
                val cy = r.centerY()
                val rad = min(w, h) * 0.36f
                canvas.drawCircle(cx, cy, rad, pSoft)
                canvas.drawCircle(cx, cy, rad, pStroke)
                canvas.drawCircle(cx, cy, rad * 0.72f, pSoftStroke)
                // Ticks around dial
                val ticks = 24
                for (i in 0 until ticks) {
                    val a = i * (Math.PI * 2.0 / ticks)
                    val inner = if (i % 6 == 0) rad * 0.80f else rad * 0.88f
                    canvas.drawLine(
                        cx + (cos(a) * inner).toFloat(),
                        cy + (sin(a) * inner).toFloat(),
                        cx + (cos(a) * rad).toFloat(),
                        cy + (sin(a) * rad).toFloat(),
                        if (i % 6 == 0) pStroke else pSoftStroke,
                    )
                }
                // 4-point compass star
                val outer = rad * 0.68f
                val waist = rad * 0.14f
                val star = Path().apply {
                    moveTo(cx, cy - outer)
                    lineTo(cx + waist, cy - waist)
                    lineTo(cx + outer, cy)
                    lineTo(cx + waist, cy + waist)
                    lineTo(cx, cy + outer)
                    lineTo(cx - waist, cy + waist)
                    lineTo(cx - outer, cy)
                    lineTo(cx - waist, cy - waist)
                    close()
                }
                canvas.drawPath(star, pStroke)
                // North pointer fill
                val north = Path().apply {
                    moveTo(cx, cy - outer)
                    lineTo(cx + waist, cy - waist)
                    lineTo(cx, cy)
                    lineTo(cx - waist, cy - waist)
                    close()
                }
                canvas.drawPath(north, pFill)
            }

            "spectrum" -> {
                val cols = if (isThumb) 6 else 10
                val cw = w / cols
                val block = (cw * 0.54f).coerceAtLeast(2f)
                val stepY = cw * 0.92f
                val maxRows = ((h * 0.88f) / stepY).toInt().coerceIn(3, 14)
                val weights = floatArrayOf(0.55f, 0.72f, 0.36f, 0.48f, 0.78f, 0.92f, 0.44f, 0.68f, 0.38f, 0.62f)
                val bot = r.bottom - (cw - block) * 0.5f
                for (c in 0 until cols) {
                    val x = r.left + c * cw + (cw - block) * 0.5f
                    val colH = (maxRows * weights[c % weights.size]).roundToInt().coerceIn(2, maxRows)
                    for (row in 0 until colH) {
                        val yBot = bot - row * stepY
                        val p = if (row == colH - 1 && c == 5) pFill else pSoft
                        canvas.drawRect(x, yBot - block, x + block, yBot, p)
                    }
                }
            }

            "blocks" -> {
                val cols = if (isThumb) 6 else 9
                val cw = w / cols
                val block = (cw * 0.56f).coerceAtLeast(2f)
                val rows = (h / cw).toInt().coerceIn(4, 16)
                for (row in 0 until rows) {
                    val density = 0.2f + (row / rows.toFloat()) * 0.6f
                    for (c in 0 until cols) {
                        val hash = ((c * 17 + row * 31) % 10) / 10f
                        if (hash < density) {
                            val x = r.left + c * cw + (cw - block) * 0.5f
                            val y = r.top + row * cw + (cw - block) * 0.5f
                            val p = if ((c + row * 7) % 11 == 0) pFill else pSoft
                            canvas.drawRect(x, y, x + block, y + block, p)
                        }
                    }
                }
            }

            "checker" -> {
                val cols = if (isThumb) 8 else 14
                val cell = w / cols
                val rows = (h / cell).toInt().coerceIn(6, 26)
                for (row in 0 until rows) {
                    val yFrac = row / rows.toFloat()
                    if (yFrac < 0.25f) continue
                    for (c in 0 until cols) {
                        if ((row + c) % 2 == 0 && (yFrac > 0.55f || (c * 3 + row) % 3 == 0)) {
                            val x = r.left + c * cell
                            val y = r.top + row * cell
                            canvas.drawRect(x + 1f, y + 1f, x + cell - 1f, y + cell - 1f, pSoft)
                        }
                    }
                }
            }

            "horizon" -> {
                val startY = r.top + h * 0.56f
                val step = if (isThumb) Theme.dp(2.5f) else Theme.dp(4f)
                var y = startY
                var idx = 0
                while (y < r.bottom) {
                    canvas.drawLine(r.left, y, r.right, y, if (idx % 3 == 0) pStroke else pSoftStroke)
                    y += step
                    idx++
                }
            }

            "terminal_grid" -> {
                val step = if (isThumb) (w / 6f).coerceAtLeast(5f) else Theme.dp(28f)
                var x = r.left + step * 0.5f
                while (x < r.right) {
                    canvas.drawLine(x, r.top, x, r.bottom, pSoftStroke)
                    x += step
                }
                var y = r.top + step * 0.5f
                while (y < r.bottom) {
                    canvas.drawLine(r.left, y, r.right, y, pSoftStroke)
                    y += step
                }
            }
        }
    }
}

package com.retro.launcher.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.roundToInt

/**
 * 1-bit pixel art icon registry (12x12 grids stored as 12-bit IntArrays).
 * Bitmaps are rendered once per (icon, sizePx, fgColor) with nearest-neighbor scaling.
 */
object Icons {
    class PixelIcon(
        val id: String,
        val label: String,
        val grid: IntArray, // 12 rows, MSB at bit 11 (left) .. bit 0 (right)
    )

    private val icons = LinkedHashMap<String, PixelIcon>()
    private fun bitmapCache(limit: Int) = object : android.util.LruCache<String, Bitmap>(limit) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val cache by lazy { bitmapCache(4 * 1024 * 1024) }
    private val fallbackCache by lazy { bitmapCache(1024 * 1024) }

    private fun rows(vararg lines: String): IntArray {
        val out = IntArray(12)
        for (r in 0 until 12) {
            val s = lines[r]
            var mask = 0
            for (c in 0 until 12) {
                if (s[c] == '#') mask = mask or (1 shl (11 - c))
            }
            out[r] = mask
        }
        return out
    }

    private fun register(id: String, label: String, vararg lines: String) {
        icons[id] = PixelIcon(id, label, rows(*lines))
    }

    init {
        register(
            "play_store", "Play",
            ".....##.....",
            ".....##.....",
            ".....##.....",
            ".....##.....",
            "..#..##..#..",
            "...#.##.#...",
            "....####....",
            ".....##.....",
            "#..........#",
            "#..........#",
            "############",
            "............",
        )
        register(
            "clock", "Clock",
            "....####....",
            "..##....##..",
            ".#........#.",
            ".#...#....#.",
            "#....#.....#",
            "#....#.....#",
            "#....####..#",
            "#..........#",
            ".#........#.",
            ".#........#.",
            "..##....##..",
            "....####....",
        )
        register(
            "settings", "Gear",
            ".....##.....",
            ".##..##..##.",
            ".##########.",
            "..########..",
            "..###..###..",
            "####....####",
            "####....####",
            "..###..###..",
            "..########..",
            ".##########.",
            ".##..##..##.",
            ".....##.....",
        )
        register(
            "heart", "Heart",
            "............",
            ".###....###.",
            "#####..#####",
            "############",
            "############",
            "############",
            ".##########.",
            "..########..",
            "...######...",
            "....####....",
            ".....##.....",
            "............",
        )
        register(
            "sparkle", "Sparkle",
            "....#.......",
            "....#.......",
            "...###......",
            "..#####.....",
            "#########...",
            "..#####.....",
            "...###......",
            "....#.......",
            "....#.....#.",
            ".........###",
            "..........#.",
            "............",
        )
        register(
            "bhim", "B",
            "............",
            "............",
            "............",
            "............",
            "...####.....",
            "...#...##...",
            "...#...##...",
            "...######...",
            "...#...##...",
            "...#...##...",
            "...####.....",
            "............",
        )
        register(
            "docs", "Docs",
            "..######....",
            "..#....##...",
            "..#....#.#..",
            "..#....####.",
            "..#.......#.",
            "..#.#####.#.",
            "..#.......#.",
            "..#.#####.#.",
            "..#.......#.",
            "..#.......#.",
            "..#########.",
            "............",
        )
        register(
            "mail", "Mail",
            "............",
            "############",
            "##........##",
            "#.#......#.#",
            "#..#....#..#",
            "#...#..#...#",
            "#....##....#",
            "#..........#",
            "#..........#",
            "############",
            "............",
            "............",
        )
        register(
            "calculator", "Calc",
            "############",
            "#..........#",
            "#.########.#",
            "#.########.#",
            "#..........#",
            "#.##.##.##.#",
            "#..........#",
            "#.##.##.##.#",
            "#..........#",
            "#.##.##.##.#",
            "#..........#",
            "############",
        )
        register(
            "calendar", "Cal",
            "..#......#..",
            "############",
            "############",
            "#..........#",
            "#.##.##.##.#",
            "#.##.##.##.#",
            "#..........#",
            "#.##.##.##.#",
            "#.##.##.##.#",
            "#..........#",
            "############",
            "............",
        )
        register(
            "music", "Music",
            "....#######.",
            "....#######.",
            "....#.....#.",
            "....#.....#.",
            "....#.....#.",
            "....#.....#.",
            "....#.....#.",
            ".####..####.",
            "#####.#####.",
            "#####.#####.",
            ".###...###..",
            "............",
        )
        register(
            "globe", "Globe",
            "....####....",
            "..##.##.##..",
            ".#..#..#..#.",
            ".#..#..#..#.",
            "############",
            "#...#..#...#",
            "#...#..#...#",
            "############",
            ".#..#..#..#.",
            ".#..#..#..#.",
            "..##.##.##..",
            "....####....",
        )
        register(
            "gallery", "Photo",
            "............",
            "############",
            "#..........#",
            "#.......##.#",
            "#.......##.#",
            "#...#......#",
            "#..###.....#",
            "#.#####.#..#",
            "##########.#",
            "############",
            "............",
            "............",
        )
        register(
            "camera", "Camera",
            "....####....",
            "############",
            "#..........#",
            "#...####...#",
            "#..#....#..#",
            "#..#....#..#",
            "#..#....#..#",
            "#..#....#..#",
            "#...####...#",
            "#..........#",
            "############",
            "............",
        )
        // Extra icons for picker & common apps
        register(
            "phone", "Phone",
            ".###........",
            "#####.......",
            "#####.......",
            ".###........",
            "..###.......",
            "...###......",
            "....###.....",
            ".....###....",
            "......#####.",
            "......#####.",
            ".......###..",
            "............",
        )
        register(
            "messages", "Chat",
            "............",
            "############",
            "#..........#",
            "#..######..#",
            "#..........#",
            "#..####....#",
            "#..........#",
            "#####..#####",
            "...#..#.....",
            "..#.#.......",
            "..##........",
            "............",
        )
        register(
            "contacts", "People",
            "....####....",
            "...######...",
            "...######...",
            "...######...",
            "....####....",
            "............",
            "..########..",
            ".##########.",
            "############",
            "############",
            "............",
            "............",
        )
        register(
            "folder", "Files",
            "............",
            "#####.......",
            "######......",
            "############",
            "#..........#",
            "#..........#",
            "#..........#",
            "#..........#",
            "#..........#",
            "############",
            "............",
            "............",
        )
        register(
            "map", "Map",
            "....####....",
            "..##....##..",
            ".#...##...#.",
            ".#..####..#.",
            ".#...##...#.",
            "..#......#..",
            "...#....#...",
            "....#..#....",
            ".....##.....",
            "............",
            "..########..",
            "............",
        )
        register(
            "terminal", "Term",
            "############",
            "#..........#",
            "#..#.......#",
            "#...#......#",
            "#....#.....#",
            "#...#......#",
            "#..#.......#",
            "#.....####.#",
            "#..........#",
            "############",
            "............",
            "............",
        )
        register(
            "video", "Video",
            "############",
            "#..........#",
            "#...#......#",
            "#...###....#",
            "#...#####..#",
            "#...#####..#",
            "#...###....#",
            "#...#......#",
            "#..........#",
            "############",
            "............",
            "............",
        )
        register(
            "wallet", "Wallet",
            "............",
            "############",
            "#..........#",
            "#..........#",
            "#.#####.##.#",
            "#..........#",
            "#..........#",
            "#..........#",
            "############",
            "............",
            "............",
            "............",
        )
        register(
            "shield", "Shield",
            "....####....",
            ".##########.",
            "#..........#",
            "#....##....#",
            "#...####...#",
            "#....##....#",
            ".#........#.",
            ".#........#.",
            "..#......#..",
            "...#....#...",
            "....####....",
            "............",
        )
        register(
            "bolt", "Bolt",
            "......###...",
            ".....###....",
            "....###.....",
            "...###......",
            "..########..",
            "..#######...",
            ".....###....",
            "....###.....",
            "...###......",
            "..###.......",
            ".##.........",
            "............",
        )
        register(
            "notes", "Notes",
            "..########..",
            "..#......#..",
            "..#.####.#..",
            "..#......#..",
            "..#.####.#..",
            "..#......#..",
            "..#.###..#..",
            "..#......#..",
            "..#......#..",
            "..########..",
            "............",
            "............",
        )
        register(
            "headphones", "Audio",
            "....####....",
            "..##....##..",
            ".#........#.",
            ".#........#.",
            "##........##",
            "###......###",
            "###......###",
            "###......###",
            ".##......##.",
            "............",
            "............",
            "............",
        )
        register(
            "tv", "TV",
            "...#....#...",
            "....#..#....",
            "############",
            "#........#.#",
            "#........#..",
            "#........#.#",
            "#........#..",
            "#........#.#",
            "############",
            "..#......#..",
            "............",
            "............",
        )
        register(
            "gamepad", "Games",
            "............",
            "............",
            "..########..",
            ".##########.",
            "#..#....##.#",
            "#.###......#",
            "#..#...##..#",
            ".##########.",
            ".###....###.",
            "............",
            "............",
            "............",
        )
        register(
            "book", "Books",
            "............",
            ".####..####.",
            "#....##....#",
            "#.##.##.##.#",
            "#....##....#",
            "#.##.##.##.#",
            "#....##....#",
            "#.##.##.##.#",
            "#....##....#",
            ".####..####.",
            "............",
            "............",
        )
        register(
            "cart", "Shop",
            "............",
            "##..........",
            ".#.#########",
            ".#.#.......#",
            ".#.#.......#",
            ".#.#.......#",
            "..##########",
            "..#.........",
            "..#########.",
            "...##...##..",
            "...##...##..",
            "............",
        )
        register(
            "bank", "Bank",
            ".....##.....",
            "...######...",
            ".##########.",
            "############",
            "..##.##.##..",
            "..##.##.##..",
            "..##.##.##..",
            "..##.##.##..",
            "..##.##.##..",
            ".##########.",
            "############",
            "............",
        )
        register(
            "compass", "Compass",
            "....####....",
            "..##....##..",
            ".#...##...#.",
            ".#...##...#.",
            "#...####...#",
            "#..##..##..#",
            "#...####...#",
            ".#...##...#.",
            ".#...##...#.",
            "..##....##..",
            "....####....",
            "............",
        )
        register(
            "cloud", "Cloud",
            "............",
            "............",
            "....####....",
            "...#....#...",
            ".###.....##.",
            "#..........#",
            "#..........#",
            "#..........#",
            ".##########.",
            "............",
            "............",
            "............",
        )
        register(
            "code", "Code",
            "............",
            "......##....",
            "......##....",
            "..#..#....#.",
            ".#...#.....#",
            "#...#......#",
            ".#..#.....#.",
            "..#.#....#..",
            "....#.......",
            "....#.......",
            "............",
            "............",
        )
        register(
            "alarm", "Timer",
            "..########..",
            "..#......#..",
            "...#....#...",
            "....####....",
            ".....##.....",
            ".....##.....",
            "....#..#....",
            "...#....#...",
            "..#.####.#..",
            "..########..",
            "............",
            "............",
        )
        register(
            "battery", "Power",
            "....####....",
            "..########..",
            "..#......#..",
            "..#.####.#..",
            "..#.####.#..",
            "..#......#..",
            "..#.####.#..",
            "..#.####.#..",
            "..#......#..",
            "..########..",
            "............",
            "............",
        )
        register(
            "radio", "Radio",
            ".....##.....",
            "..#..##..#..",
            ".#..####..#.",
            "#..#.##.#..#",
            ".#...##...#.",
            "....####....",
            "....#..#....",
            "...#....#...",
            "...######...",
            "..#......#..",
            "............",
            "............",
        )
        register(
            "lock", "Lock",
            "....####....",
            "...#....#...",
            "...#....#...",
            "..########..",
            "..########..",
            "..###..###..",
            "..###..###..",
            "..########..",
            "..########..",
            "..########..",
            "............",
            "............",
        )
        register(
            "sun", "Weather",
            ".....##.....",
            ".#...##...#.",
            "..#......#..",
            "....####....",
            "##.######.##",
            "##.######.##",
            "....####....",
            "..#......#..",
            ".#...##...#.",
            ".....##.....",
            "............",
            "............",
        )
        register(
            "rss", "News",
            "############",
            "#..........#",
            "#.#####.##.#",
            "#.......##.#",
            "#.#####....#",
            "#.########.#",
            "#..........#",
            "#.########.#",
            "#..........#",
            "############",
            "............",
            "............",
        )
        register(
            "search", "Search",
            "....####....",
            "..##....##..",
            ".#........#.",
            ".#........#.",
            ".#........#.",
            "..##....##..",
            "....#####...",
            ".......###..",
            "........###.",
            ".........###",
            "............",
            "............",
        )
        register(
            "train", "Transit",
            "...######...",
            "..#......#..",
            "..#.####.#..",
            "..#.####.#..",
            "..#......#..",
            "..#.#..#.#..",
            "..########..",
            "...#....#...",
            "..#......#..",
            ".#........#.",
            "............",
            "............",
        )
    }

    fun all(): List<PixelIcon> = icons.values.toList()

    fun get(id: String): PixelIcon? = icons[id]

    fun clearCache() {
        cache.evictAll()
        fallbackCache.evictAll()
    }

    fun resolveIconId(packageName: String, label: String, overrideId: String?): String? {
        if (!overrideId.isNullOrEmpty() && overrideId != "auto" && icons.containsKey(overrideId)) {
            return overrideId
        }
        val pkg = packageName.lowercase()
        val lbl = label.lowercase()
        return when {
            pkg == "com.android.vending" || "play store" in lbl -> "play_store"
            "deskclock" in pkg || "clock" in pkg || lbl == "clock" -> "clock"
            pkg.endsWith(".settings") || "com.android.settings" == pkg || lbl == "settings" -> "settings"
            "shealth" in pkg || "health" in pkg || "fit" in pkg -> "heart"
            "insights" in lbl -> "heart"
            "chatgpt" in pkg || "openai" in pkg || "gemini" in pkg || "claude" in pkg -> "sparkle"
            "upi" in pkg || "bhim" in pkg || "bhim" in lbl -> "bhim"
            "docs" in pkg || "editors.docs" in pkg || lbl == "docs" || "word" in pkg -> "docs"
            "gm" == pkg || "google.android.gm" in pkg || "zoho.mail" in pkg || "mail" in pkg || "email" in pkg -> "mail"
            "calculator" in pkg || "calc" in pkg || lbl == "calculator" -> "calculator"
            "calendar" in pkg || lbl == "calendar" -> "calendar"
            "youtube.music" in pkg || "music" in pkg || "spotify" in pkg -> "music"
            "browser" in pkg || "chrome" in pkg || "sbrowser" in pkg || "firefox" in pkg || "duckduckgo" in pkg -> "globe"
            "gallery" in pkg || "photos" in pkg || lbl == "gallery" -> "gallery"
            "camera" in pkg || lbl == "camera" -> "camera"
            "dialer" in pkg || "telecom" in pkg || pkg == "com.samsung.android.dialer" || lbl == "phone" -> "phone"
            "messaging" in pkg || "mms" in pkg || "whatsapp" in pkg || "telegram" in pkg || lbl == "messages" -> "messages"
            "contacts" in pkg || lbl == "contacts" -> "contacts"
            "documentsui" in pkg || "myfiles" in pkg || "files" in pkg -> "folder"
            "maps" in pkg || "waze" in pkg -> "map"
            "youtube" in pkg || "vlc" in pkg || "video" in pkg -> "video"
            "term" in pkg || "ssh" in pkg -> "terminal"
            "wallet" in pkg || "gpay" in pkg || "paisa" in pkg || "paytm" in pkg -> "wallet"
            "authenticator" in pkg || "auth" in pkg || "bitwarden" in pkg || "1password" in pkg -> "shield"
            "keep" in pkg || "notes" in pkg || "notion" in pkg || "obsidian" in pkg || "todo" in pkg -> "notes"
            "audible" in pkg || "podcast" in pkg || "soundcloud" in pkg || "poweramp" in pkg -> "headphones"
            "netflix" in pkg || "prime" in pkg || "hotstar" in pkg || "disney" in pkg || "twitch" in pkg || "plex" in pkg -> "tv"
            "game" in pkg || "retroarch" in pkg || "steam" in pkg || "roblox" in pkg || "minecraft" in pkg -> "gamepad"
            "kindle" in pkg || "books" in pkg || "moonreader" in pkg -> "book"
            "amazon" in pkg || "flipkart" in pkg || "myntra" in pkg || "swiggy" in pkg || "zomato" in pkg -> "cart"
            "bank" in pkg || "hdfc" in pkg || "icici" in pkg || "sbi" in pkg || "kotak" in pkg -> "bank"
            "drive" in pkg || "dropbox" in pkg || "onedrive" in pkg || "nextcloud" in pkg -> "cloud"
            "github" in pkg || "gitlab" in pkg || "vscode" in pkg || "termux" in pkg -> "code"
            "timer" in pkg || "pomodoro" in pkg -> "alarm"
            "battery" in pkg || "accubattery" in pkg || "ampere" in pkg -> "battery"
            "radio" in pkg || "tunein" in pkg -> "radio"
            "keepass" in pkg || "vault" in pkg || "proton" in pkg -> "lock"
            "weather" in pkg || "windy" in pkg || "accuweather" in pkg -> "sun"
            "reddit" in pkg || "news" in pkg || "feedly" in pkg || "twitter" in pkg -> "rss"
            "search" in pkg || "perplexity" in pkg || "lens" in pkg -> "search"
            "uber" in pkg || "ola" in pkg || "rapido" in pkg || "irctc" in pkg || "metro" in pkg -> "train"
            else -> null
        }
    }

    private val nearestPaint by lazy {
        Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
            isDither = false
        }
    }

    private val smoothPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }

    /**
     * Returns a cached Bitmap of [sizePx] x [sizePx] styled by [style] (defaults to active [Theme.iconStyle])
     * and tinted in the active Theme palette.
     */
    fun getBitmap(
        packageName: String,
        label: String,
        overrideId: String?,
        sizePx: Int,
        style: IconStyle = Theme.iconStyle,
    ): Bitmap {
        val safeSz = sizePx.coerceAtLeast(8)
        val id = resolveIconId(packageName, label, overrideId)
        val fg = Theme.fg
        val ink = Theme.ink
        val bg = Theme.bg
        val dim = Theme.dim

        val cacheKey = "${id ?: "fb_${label.trim().firstOrNull()?.uppercaseChar() ?: '?'}"}@$safeSz@$fg@$ink@$bg@$dim@${style.key}"
        val map = if (id != null) cache else fallbackCache
        map[cacheKey]?.let { return it }

        val glyphPaintColor = when (style) {
            IconStyle.INVERTED -> ink
            else -> fg
        }
        val glyphSz = when (style) {
            IconStyle.PIXEL -> safeSz
            IconStyle.DOT_MATRIX -> (safeSz * 0.86f).roundToInt().coerceAtLeast(12)
            else -> (safeSz * 0.60f).roundToInt().coerceAtLeast(6)
        }

        val glyphBmp: Bitmap = if (id != null) {
            val icon = icons.getValue(id)
            if (style == IconStyle.DOT_MATRIX) {
                val dotBmp = Bitmap.createBitmap(glyphSz, glyphSz, Bitmap.Config.ARGB_8888)
                val dotCanvas = Canvas(dotBmp)
                val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL }
                val step = glyphSz / 12f
                val dotW = (step * 0.72f).coerceAtLeast(1f)
                val off = (step - dotW) * 0.5f
                for (r in 0 until 12) {
                    val mask = icon.grid[r]
                    for (c in 0 until 12) {
                        val on = (mask and (1 shl (11 - c))) != 0
                        if (on) {
                            dotP.color = glyphPaintColor
                            dotP.alpha = 255
                        } else {
                            dotP.color = dim
                            dotP.alpha = 36
                        }
                        val dx = c * step + off
                        val dy = r * step + off
                        dotCanvas.drawRect(dx, dy, dx + dotW, dy + dotW, dotP)
                    }
                }
                dotBmp
            } else {
                val src = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
                for (r in 0 until 12) {
                    val mask = icon.grid[r]
                    for (c in 0 until 12) {
                        if ((mask and (1 shl (11 - c))) != 0) {
                            src.setPixel(c, r, glyphPaintColor)
                        }
                    }
                }
                val scaled = Bitmap.createBitmap(glyphSz, glyphSz, Bitmap.Config.ARGB_8888)
                val p = if (style == IconStyle.VECTOR) smoothPaint else nearestPaint
                Canvas(scaled).drawBitmap(src, Rect(0, 0, 12, 12), Rect(0, 0, glyphSz, glyphSz), p)
                src.recycle()
                scaled
            }
        } else {
            val ch = label.trim().firstOrNull()?.uppercaseChar() ?: '?'
            val fb = Bitmap.createBitmap(glyphSz, glyphSz, Bitmap.Config.ARGB_8888)
            val c = Canvas(fb)
            if (style == IconStyle.PIXEL) {
                val border = (glyphSz / 12f).roundToInt().coerceAtLeast(2).toFloat()
                val half = border * 0.5f
                val strokeP = Paint().apply {
                    color = glyphPaintColor
                    this.style = Paint.Style.STROKE
                    strokeWidth = border
                    isAntiAlias = false
                }
                c.drawRect(half, half, glyphSz - half, glyphSz - half, strokeP)
            }
            val textP = Paint().apply {
                if (style == IconStyle.VECTOR) {
                    Fonts.applyMono(this, glyphSz * 0.62f, glyphPaintColor)
                } else {
                    Fonts.applyPixel(this, glyphSz * (if (style == IconStyle.PIXEL) 0.52f else 0.72f), glyphPaintColor)
                }
                textAlign = Paint.Align.CENTER
            }
            val fm = textP.fontMetrics
            val baseline = (glyphSz * 0.5f - (fm.ascent + fm.descent) * 0.5f).roundToInt().toFloat()
            c.drawText(ch.toString(), (glyphSz * 0.5f).roundToInt().toFloat(), baseline, textP)
            fb
        }

        if (style == IconStyle.PIXEL) {
            map.put(cacheKey, glyphBmp)
            return glyphBmp
        }

        val dst = Bitmap.createBitmap(safeSz, safeSz, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(dst)
        val strokePx = (safeSz / 18f).coerceAtLeast(1.5f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val szF = safeSz.toFloat()

        when (style) {
            IconStyle.FRAMED -> {
                val sh = (safeSz * 0.08f).coerceAtLeast(2f)
                paint.isAntiAlias = false
                paint.style = Paint.Style.FILL
                paint.color = dim
                canvas.drawRect(sh, sh, szF, szF, paint)
                paint.color = bg
                canvas.drawRect(0f, 0f, szF - sh, szF - sh, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokePx
                paint.color = fg
                val half = strokePx * 0.5f
                canvas.drawRect(half, half, szF - sh - half, szF - sh - half, paint)
                val gx = ((szF - sh - glyphSz) * 0.5f).roundToInt().toFloat()
                val gy = ((szF - sh - glyphSz) * 0.5f).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, gx, gy, nearestPaint)
            }

            IconStyle.INVERTED -> {
                paint.isAntiAlias = false
                paint.style = Paint.Style.FILL
                paint.color = fg
                val cut = (safeSz * 0.08f).roundToInt().toFloat().coerceAtLeast(1f)
                canvas.drawRect(cut, 0f, szF - cut, szF, paint)
                canvas.drawRect(0f, cut, szF, szF - cut, paint)
                val gx = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                val gy = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, gx, gy, nearestPaint)
            }

            IconStyle.DITHER -> {
                paint.isAntiAlias = false
                paint.style = Paint.Style.FILL
                paint.color = dim
                val step = (safeSz / 12).coerceAtLeast(2)
                var yy = 0
                while (yy < safeSz) {
                    var xx = if ((yy / step) % 2 == 0) 0 else step / 2
                    while (xx < safeSz) {
                        canvas.drawRect(xx.toFloat(), yy.toFloat(), (xx + step / 2).coerceAtLeast(xx + 1).toFloat(), (yy + 1).toFloat(), paint)
                        xx += step
                    }
                    yy += step
                }
                val innerPad = (safeSz * 0.16f).roundToInt().toFloat()
                paint.color = bg
                canvas.drawRect(innerPad, innerPad, szF - innerPad, szF - innerPad, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokePx
                paint.color = fg
                val half = strokePx * 0.5f
                canvas.drawRect(half, half, szF - half, szF - half, paint)
                val gx = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                val gy = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, gx, gy, nearestPaint)
            }

            IconStyle.VECTOR -> {
                val r = szF * 0.22f
                val half = strokePx * 0.5f
                val rect = RectF(half, half, szF - half, szF - half)
                paint.isAntiAlias = true
                paint.style = Paint.Style.FILL
                paint.color = dim
                paint.alpha = 38
                canvas.drawRoundRect(rect, r, r, paint)
                paint.alpha = 255
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokePx
                paint.color = fg
                canvas.drawRoundRect(rect, r, r, paint)
                val gx = (szF - glyphSz) * 0.5f
                val gy = (szF - glyphSz) * 0.5f
                canvas.drawBitmap(glyphBmp, gx, gy, smoothPaint)
            }

            IconStyle.CIRCLE_BADGE -> {
                val cx = szF * 0.5f
                val rad = (szF - strokePx) * 0.48f
                paint.isAntiAlias = true
                paint.style = Paint.Style.FILL
                paint.color = dim
                paint.alpha = 46
                canvas.drawCircle(cx, cx, rad, paint)
                paint.alpha = 255
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokePx
                paint.color = fg
                canvas.drawCircle(cx, cx, rad, paint)
                paint.strokeWidth = (strokePx * 0.65f).coerceAtLeast(1f)
                paint.color = dim
                canvas.drawCircle(cx, cx, rad * 0.84f, paint)
                val gx = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                val gy = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, gx, gy, nearestPaint)
            }

            IconStyle.CRT_SCAN -> {
                paint.isAntiAlias = false
                paint.style = Paint.Style.FILL
                paint.color = bg
                canvas.drawRect(0f, 0f, szF, szF, paint)
                paint.color = dim
                paint.alpha = 64
                val step = (safeSz / 10).coerceAtLeast(2)
                var yy = 1
                while (yy < safeSz - 1) {
                    canvas.drawRect(strokePx, yy.toFloat(), szF - strokePx, (yy + 1).toFloat(), paint)
                    yy += step
                }
                paint.alpha = 255
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokePx
                paint.color = fg
                val half = strokePx * 0.5f
                canvas.drawRect(half, half, szF - half, szF - half, paint)
                val gx = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                val gy = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, gx, gy, nearestPaint)
            }

            IconStyle.CHISEL -> {
                val bev = (safeSz * 0.10f).roundToInt().coerceAtLeast(2).toFloat()
                paint.isAntiAlias = false
                paint.style = Paint.Style.FILL
                paint.color = dim
                paint.alpha = 52
                canvas.drawRect(0f, 0f, szF, szF, paint)
                paint.alpha = 255
                // Bright top & left highlight edges
                paint.color = fg
                canvas.drawRect(0f, 0f, szF, bev, paint)
                canvas.drawRect(0f, 0f, bev, szF, paint)
                // Dark / ink bottom & right bevel edges
                paint.color = ink
                canvas.drawRect(bev, szF - bev, szF, szF, paint)
                canvas.drawRect(szF - bev, bev, szF, szF, paint)
                val gx = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                val gy = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, gx, gy, nearestPaint)
            }

            IconStyle.DOT_MATRIX -> {
                paint.isAntiAlias = false
                paint.style = Paint.Style.FILL
                paint.color = dim
                paint.alpha = 28
                canvas.drawRect(0f, 0f, szF, szF, paint)
                paint.alpha = 255
                val gx = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                val gy = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, gx, gy, nearestPaint)
            }

            IconStyle.CROSSHAIR -> {
                paint.isAntiAlias = false
                paint.style = Paint.Style.FILL
                paint.color = fg
                val arm = (szF * 0.24f).roundToInt().toFloat().coerceAtLeast(3f)
                val thick = strokePx.coerceAtLeast(1.5f)
                // Four viewfinder corner L-brackets
                canvas.drawRect(0f, 0f, arm, thick, paint)
                canvas.drawRect(0f, 0f, thick, arm, paint)
                canvas.drawRect(szF - arm, 0f, szF, thick, paint)
                canvas.drawRect(szF - thick, 0f, szF, arm, paint)
                canvas.drawRect(0f, szF - thick, arm, szF, paint)
                canvas.drawRect(0f, szF - arm, thick, szF, paint)
                canvas.drawRect(szF - arm, szF - thick, szF, szF, paint)
                canvas.drawRect(szF - thick, szF - arm, szF, szF, paint)
                val gx = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                val gy = ((szF - glyphSz) * 0.5f).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, gx, gy, nearestPaint)
            }

            IconStyle.FILM, IconStyle.PORT, IconStyle.DISC, IconStyle.FOLD, IconStyle.GEM,
            IconStyle.UNDERLINE, IconStyle.LEAF, IconStyle.HALO, IconStyle.SHIELD, IconStyle.RAILS -> {
                canvas.save()
                canvas.scale(szF / 100f, szF / 100f)
                paint.color = dim
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4.5f
                paint.strokeJoin = Paint.Join.ROUND
                when (style) {
                    IconStyle.FILM -> {
                        paint.style = Paint.Style.FILL
                        for (i in 0..4) for (y in listOf(4f, 87f)) canvas.drawRect(3 + i * 20f, y, 16 + i * 20f, y + 9, paint)
                    }
                    IconStyle.PORT -> {
                        canvas.drawCircle(50f, 50f, 40f, paint)
                        repeat(8) {
                            canvas.drawLine(50f, 0f, 50f, 9f, paint)
                            canvas.rotate(45f, 50f, 50f)
                        }
                    }
                    IconStyle.DISC -> {
                        canvas.drawCircle(50f, 50f, 47f, paint)
                        canvas.drawArc(11f, 11f, 89f, 89f, 200f, 90f, false, paint)
                        canvas.drawArc(11f, 11f, 89f, 89f, 20f, 90f, false, paint)
                    }
                    IconStyle.FOLD -> canvas.drawPath(android.graphics.Path().apply {
                        moveTo(6f, 5f); lineTo(72f, 5f); lineTo(94f, 27f); lineTo(94f, 95f); lineTo(6f, 95f); close()
                        moveTo(72f, 5f); lineTo(72f, 27f); lineTo(94f, 27f)
                    }, paint)
                    IconStyle.GEM -> canvas.drawPath(android.graphics.Path().apply {
                        moveTo(50f, 3f); lineTo(94f, 26f); lineTo(94f, 74f); lineTo(50f, 97f)
                        lineTo(6f, 74f); lineTo(6f, 26f); close()
                    }, paint)
                    IconStyle.UNDERLINE -> {
                        paint.strokeWidth = 7f
                        canvas.drawLine(9f, 94f, 91f, 86f, paint)
                    }
                    IconStyle.LEAF -> canvas.drawRoundRect(4f, 4f, 96f, 96f, 44f, 44f, paint).also {
                        canvas.drawPath(android.graphics.Path().apply {
                            moveTo(4f, 50f); lineTo(4f, 96f); lineTo(50f, 96f)
                            moveTo(96f, 50f); lineTo(96f, 4f); lineTo(50f, 4f)
                        }, paint)
                    }
                    IconStyle.HALO -> repeat(3) {
                        canvas.drawArc(5f, 5f, 95f, 95f, 10f, 96f, false, paint)
                        canvas.rotate(120f, 50f, 50f)
                    }
                    IconStyle.SHIELD -> canvas.drawPath(android.graphics.Path().apply {
                        moveTo(6f, 6f); lineTo(94f, 6f); lineTo(94f, 58f); quadTo(94f, 82f, 50f, 98f)
                        quadTo(6f, 82f, 6f, 58f); close()
                    }, paint)
                    IconStyle.RAILS -> for (x in listOf(6f, 94f)) {
                        canvas.drawLine(x, 5f, x, 95f, paint)
                        canvas.drawLine(x, 13f, 50f + (x - 50f) * 0.73f, 13f, paint)
                        canvas.drawLine(x, 87f, 50f + (x - 50f) * 0.73f, 87f, paint)
                    }
                    else -> error("Unexpected icon style")
                }
                canvas.restore()
                val offset = ((szF - glyphSz) / 2).roundToInt().toFloat()
                canvas.drawBitmap(glyphBmp, offset, offset, nearestPaint)
            }
            IconStyle.PIXEL -> {}
        }

        glyphBmp.recycle()
        map.put(cacheKey, dst)
        return dst
    }
}

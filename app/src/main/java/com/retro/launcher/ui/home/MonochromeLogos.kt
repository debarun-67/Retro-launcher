package com.retro.launcher.ui.home

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import com.retro.launcher.core.BgExecutor
import com.retro.launcher.core.Icons
import com.retro.launcher.core.Theme
import com.retro.launcher.data.AppEntry
import com.retro.launcher.data.AppFolder
import com.retro.launcher.data.AppRepo
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates and caches clean forced-faded monochrome logos tinted to the active Theme palette.
 * Supports non-blocking cache lookup + background prewarming so folder swipes never drop frames.
 */
object MonochromeLogos {
    private val cache = LruCache<String, Bitmap>(240)
    private val pendingKeys = ConcurrentHashMap.newKeySet<String>()
    private var lastThemeSig: String = ""

    fun clear() {
        cache.evictAll()
        pendingKeys.clear()
        lastThemeSig = "${Theme.bg}|${Theme.fg}|${Theme.dim}|${Theme.isLight}"
    }

    fun clearIfThemeChanged() {
        val sig = "${Theme.bg}|${Theme.fg}|${Theme.dim}|${Theme.isLight}"
        if (sig != lastThemeSig) {
            cache.evictAll()
            pendingKeys.clear()
            lastThemeSig = sig
        }
    }

    private fun cacheKey(app: AppEntry, iconOverride: String?, sz: Int, subtle: Boolean): String {
        val tintColor = if (subtle) Theme.dim else Theme.fg
        val alphaTarget = if (subtle) 128 else 195
        return "${app.key}|${Theme.bg}|$tintColor|$alphaTarget|$sz|${iconOverride.orEmpty()}"
    }

    /** Non-blocking cache lookup for onDraw; queues async decode/tint on miss and triggers onReady once loaded. */
    fun getFadedLogoNonBlocking(
        context: Context,
        app: AppEntry,
        iconOverride: String?,
        sizePx: Int,
        subtle: Boolean,
        onReady: () -> Unit,
    ): Bitmap? {
        val sz = sizePx.coerceIn(12, 160)
        val key = cacheKey(app, iconOverride, sz, subtle)
        cache.get(key)?.let { return it }
        if (pendingKeys.add(key)) {
            BgExecutor.execute {
                try {
                    getFadedLogo(context, app, iconOverride, sz, subtle)
                } finally {
                    pendingKeys.remove(key)
                }
                BgExecutor.postMain(onReady)
            }
        }
        return null
    }

    /** Pre-warms visible folder logos in the background before the user swipes. */
    fun prewarmFolders(
        context: Context,
        folders: List<AppFolder>,
        appRepo: AppRepo,
        bigIconPx: Int,
        miniIconPx: Int,
        onFinished: () -> Unit,
    ) {
        val snapshot = folders.toList()
        if (snapshot.isEmpty()) return
        val bigSz = bigIconPx.coerceIn(12, 160)
        val miniSz = miniIconPx.coerceIn(10, 96)
        BgExecutor.execute {
            for (folder in snapshot) {
                val fApps = folder.apps
                for (q in 0 until 3) {
                    val app = fApps.getOrNull(q) ?: continue
                    val key = cacheKey(app, appRepo.iconOverride(app.key), bigSz, false)
                    if (cache.get(key) == null) {
                        getFadedLogo(context, app, appRepo.iconOverride(app.key), bigSz, false)
                    }
                }
                if (fApps.size <= 4) {
                    val fourth = fApps.getOrNull(3)
                    if (fourth != null) {
                        val key = cacheKey(fourth, appRepo.iconOverride(fourth.key), bigSz, false)
                        if (cache.get(key) == null) {
                            getFadedLogo(context, fourth, appRepo.iconOverride(fourth.key), bigSz, false)
                        }
                    }
                } else {
                    for (m in 0 until 4) {
                        val mApp = fApps.getOrNull(3 + m) ?: break
                        val key = cacheKey(mApp, appRepo.iconOverride(mApp.key), miniSz, true)
                        if (cache.get(key) == null) {
                            getFadedLogo(context, mApp, appRepo.iconOverride(mApp.key), miniSz, true)
                        }
                    }
                }
            }
            BgExecutor.postMain(onFinished)
        }
    }

    fun getFadedLogo(
        context: Context,
        app: AppEntry,
        iconOverride: String?,
        sizePx: Int,
        subtle: Boolean = false,
    ): Bitmap {
        val sz = sizePx.coerceIn(12, 160)
        val tintColor = if (subtle) Theme.dim else Theme.fg
        val alphaTarget = if (subtle) 128 else 195
        val key = cacheKey(app, iconOverride, sz, subtle)
        cache.get(key)?.let { return it }

        val drawable: Drawable? = try {
            context.packageManager.getApplicationIcon(app.packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: Exception) {
            null
        }

        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val localPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (drawable != null) {
            val raw = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
            val rc = Canvas(raw)
            val gray = ColorMatrix().apply { setSaturation(0f) }
            val cf = ColorMatrixColorFilter(gray)

            val adaptive = drawable as? AdaptiveIconDrawable
            val fgLayer = adaptive?.foreground
            if (fgLayer != null) {
                val expand = (sz * 0.22f).roundToInt()
                fgLayer.setBounds(-expand, -expand, sz + expand, sz + expand)
                fgLayer.colorFilter = cf
                fgLayer.draw(rc)
                fgLayer.colorFilter = null
            } else {
                drawable.setBounds(0, 0, sz, sz)
                drawable.colorFilter = cf
                drawable.draw(rc)
                drawable.colorFilter = null
            }

            val pixels = IntArray(sz * sz)
            raw.getPixels(pixels, 0, sz, 0, 0, sz, sz)
            raw.recycle()

            val tr = Color.red(tintColor)
            val tg = Color.green(tintColor)
            val tb = Color.blue(tintColor)
            val br = Color.red(Theme.bg)
            val bg = Color.green(Theme.bg)
            val bb = Color.blue(Theme.bg)

            val isLegacyBox = fgLayer == null
            for (i in pixels.indices) {
                val p = pixels[i]
                val a = (p ushr 24) and 0xFF
                if (a < 20) {
                    pixels[i] = 0
                    continue
                }
                val lum = (p and 0xFF) / 255f
                val norm = if (Theme.isLight) 1f - lum else lum
                val mix = if (isLegacyBox) {
                    max(0.10f, min(0.95f, norm * 0.85f))
                } else {
                    max(0.28f, min(1f, norm * 0.72f + 0.28f))
                }
                val r = (br + (tr - br) * mix).toInt().coerceIn(0, 255)
                val g = (bg + (tg - bg) * mix).toInt().coerceIn(0, 255)
                val b = (bb + (tb - bb) * mix).toInt().coerceIn(0, 255)
                val outA = ((a * alphaTarget) / 255).coerceIn(0, 255)
                pixels[i] = (outA shl 24) or (r shl 16) or (g shl 8) or b
            }
            bmp.setPixels(pixels, 0, sz, 0, 0, sz, sz)
        } else {
            val retro = Icons.getBitmap(app.packageName, app.displayLabel, iconOverride, sz)
            localPaint.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
            localPaint.alpha = alphaTarget
            canvas.drawBitmap(retro, 0f, 0f, localPaint)
        }

        cache.put(key, bmp)
        return bmp
    }

    /** Converts a raw album cover bitmap into a high-contrast monochrome retro image for the media card. */
    fun toMonochromeArt(src: Bitmap, sizePx: Int): Bitmap {
        val sz = sizePx.coerceIn(24, 240)
        val scaled = Bitmap.createScaledBitmap(src, sz, sz, true)
        val out = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(sz * sz)
        scaled.getPixels(pixels, 0, sz, 0, 0, sz, sz)
        if (scaled !== src) scaled.recycle()

        val fr = Color.red(Theme.fg)
        val fgC = Color.green(Theme.fg)
        val fb = Color.blue(Theme.fg)
        val br = Color.red(Theme.bg)
        val bgC = Color.green(Theme.bg)
        val bb = Color.blue(Theme.bg)

        for (i in pixels.indices) {
            val p = pixels[i]
            val lum = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)) / 255f
            val t = if (Theme.isLight) 1f - lum else lum
            val r = (br + (fr - br) * t).toInt().coerceIn(0, 255)
            val g = (bgC + (fgC - bgC) * t).toInt().coerceIn(0, 255)
            val b = (bb + (fb - bb) * t).toInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        out.setPixels(pixels, 0, sz, 0, 0, sz, sz)
        return out
    }
}

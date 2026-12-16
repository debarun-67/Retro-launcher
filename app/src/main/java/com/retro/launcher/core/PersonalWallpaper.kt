package com.retro.launcher.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.util.AtomicFile
import java.io.File

object PersonalWallpaper {
    val style = HomeStyleSpec("photo", "My photo", "Personal wallpaper")
    var active: Bitmap? = null
        private set

    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "home-photo.png"))

    fun bytes(context: Context): ByteArray = file(context).readFully()

    fun unpack(bytes: ByteArray): Bitmap {
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        require(options.outMimeType == "image/png" && options.outWidth in 1..2560 &&
            options.outHeight in 1..2560 && options.outWidth.toLong() * options.outHeight <= 3201000)
        return requireNotNull(android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
    }

    fun restore(context: Context, onReady: () -> Unit) {
        if (active != null) return
        BgExecutor.execute {
            val photo = runCatching {
                file(context).openRead().use { android.graphics.BitmapFactory.decodeStream(it) }
            }.getOrNull() ?: return@execute
            BgExecutor.postMain {
                if (active == null) active = photo
                onReady()
            }
        }
    }

    fun decode(context: Context, uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = info.size
            val scale = minOf(1f, 2560f / maxOf(size.width, size.height),
                kotlin.math.sqrt(3200000f / size.width / size.height))
            decoder.setTargetSize(maxOf(1, (size.width * scale).toInt()), maxOf(1, (size.height * scale).toInt()))
        }
    }

    fun save(context: Context, photo: Bitmap, done: (Boolean) -> Unit) {
        BgExecutor.execute {
            val saved = runCatching {
                val target = file(context)
                val stream = target.startWrite()
                try {
                    check(photo.compress(Bitmap.CompressFormat.PNG, 100, stream))
                    target.finishWrite(stream)
                } catch (e: Exception) {
                    target.failWrite(stream)
                    throw e
                }
            }.isSuccess
            BgExecutor.postMain {
                if (saved) active = photo
                done(saved)
            }
        }
    }

    // Home redraws on every swipe. Keep drawing state separate from wallpaper export.
    private val drawingState = ThreadLocal.withInitial { Paint(Paint.FILTER_BITMAP_FLAG) to RectF() }

    fun draw(canvas: Canvas, photo: Bitmap, w: Float, h: Float, strength: Int) {
        val scale = maxOf(w / photo.width, h / photo.height)
        val x = (w - photo.width * scale) / 2
        val y = (h - photo.height * scale) / 2
        val (paint, destination) = drawingState.get()!!
        destination.set(x, y, w - x, h - y)
        paint.alpha = when (strength) {
            0 -> 55
            2 -> 185
            else -> 105
        }
        canvas.drawBitmap(photo, null, destination, paint)
    }
}

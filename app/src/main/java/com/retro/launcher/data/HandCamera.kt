package com.retro.launcher.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.retro.launcher.core.HandCommands
import com.retro.launcher.core.QrTrigger
import kotlin.math.hypot

/** One foreground-only camera session. No preview surface, file writer or network client. */
internal class HandCamera(
    context: Context,
    private val rotation: Int,
    bindings: Map<String, String>,
    paymentsOnly: Boolean,
    private val qrApp: String?,
    private val onResult: (String, HandCommands.Action?, String?, String?) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val app = context.applicationContext
    private val cameraManager = app.getSystemService(CameraManager::class.java)!!
    private val thread = HandlerThread("RetroHand").apply { start() }
    private val worker = Handler(thread.looper)
    private val gate = HandCommands(bindings)
    private val qr = qrApp?.let { QrTrigger(paymentsOnly) }
    private var qrTime = -1000L
    private var qrTriggered = false
    private var luma = ByteArray(0)
    @Volatile private var stopped = false
    private var camera: CameraDevice? = null
    private var reader: ImageReader? = null
    private var recognizer: GestureRecognizer? = null
    private var lastFrame = -1000L
    private var lastPrompt = ""

    private fun fail(stage: String, error: Throwable? = null) {
        val message = when (error) {
            is SecurityException -> "Camera blocked. Check the Camera access switch and app permission."
            is CameraAccessException -> when (error.reason) {
                CameraAccessException.CAMERA_IN_USE, CameraAccessException.MAX_CAMERAS_IN_USE ->
                    "Camera busy. Close other camera apps and retry."
                CameraAccessException.CAMERA_DISABLED -> "Camera disabled by device settings."
                else -> "Front camera error ${error.reason} while starting $stage"
            }
            null -> stage
            else -> "$stage failed (${error.javaClass.simpleName})"
        }
        app.mainExecutor.execute { if (!stopped) onError(message) }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        worker.post {
            var stage = "Camera lookup"
            try {
                val id = cameraManager.cameraIdList.firstOrNull {
                    cameraManager.getCameraCharacteristics(it)[CameraCharacteristics.LENS_FACING] ==
                        CameraCharacteristics.LENS_FACING_FRONT
                } ?: return@post fail("No front camera detected")
                val info = cameraManager.getCameraCharacteristics(id)
                val degrees = ((info[CameraCharacteristics.SENSOR_ORIENTATION] ?: 0) + rotation) % 360
                val sizes = info[CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP]!!
                    .getOutputSizes(ImageFormat.YUV_420_888)
                val size = sizes.asList()
                    .minByOrNull { kotlin.math.abs(it.width - if (qr == null) 320 else 640) + kotlin.math.abs(it.height - if (qr == null) 240 else 480) }
                    ?: return@post fail("Front camera has no compatible video stream")
                stage = "Hand model"
                val options = GestureRecognizer.GestureRecognizerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("retro_hand.task").build())
                    .setRunningMode(RunningMode.VIDEO)
                    .setNumHands(1)
                    .setMinHandDetectionConfidence(0.52f)
                    .setMinHandPresenceConfidence(0.52f)
                    .setMinTrackingConfidence(0.50f)
                    .build()
                recognizer = GestureRecognizer.createFromOptions(app, options)
                if (stopped) return@post
                stage = "Camera stream"
                val frames = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 3)
                reader = frames
                val converter = FrameConverter(size.width, size.height, degrees)
                frames.setOnImageAvailableListener({ source ->
                    if (!stopped) try {
                        source.acquireLatestImage()?.use { frame ->
                            val now = SystemClock.elapsedRealtime()
                            if (qrTriggered) return@use
                            if (qr != null && now - qrTime >= 260L) {
                                qrTime = now
                                if (qr.scan(luminance(frame), frame.width, frame.height, now)) {
                                    val payment = qr.paymentUri
                                    qrTriggered = true
                                    app.mainExecutor.execute {
                                        if (!stopped) onResult("PALM", HandCommands.Action.APP, qrApp, payment)
                                    }
                                    return@use
                                }
                            }
                            if (now - lastFrame >= (if (gate.tracking) 105L else 230L)) {
                                lastFrame = now
                                analyze(converter.convert(frame), now)
                            }
                        }
                    } catch (e: Exception) { fail("Frame processing", e) }
                    catch (e: LinkageError) { fail("Hand engine", e) }
                }, worker)
                // Main executor also receives late callbacks after a quick toggle-off.
                stage = "Front camera"
                cameraManager.openCamera(id, app.mainExecutor, object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        if (stopped) return device.close()
                        camera = device
                        try {
                            configure(device, info, frames)
                        } catch (e: Exception) { fail("Camera session", e) }
                    }
                    override fun onDisconnected(device: CameraDevice) { device.close(); fail("Front camera disconnected") }
                    override fun onError(device: CameraDevice, error: Int) {
                        device.close()
                        fail(when (error) {
                            ERROR_CAMERA_IN_USE, ERROR_MAX_CAMERAS_IN_USE -> "Camera busy. Close other camera apps and retry."
                            ERROR_CAMERA_DISABLED -> "Camera disabled by device settings."
                            else -> "Front camera device error $error"
                        })
                    }
                })
            } catch (e: Exception) { fail(stage, e) }
            catch (e: LinkageError) { fail(stage, e) }
        }
    }

    @Suppress("DEPRECATION")
    private fun configure(device: CameraDevice, info: CameraCharacteristics, frames: ImageReader) {
        val surface = frames.surface
        device.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(session: CameraCaptureSession) {
                if (stopped) return session.close()
                try {
                    val request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                    request.addTarget(surface)
                    info[CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES]
                        ?.filter { it.upper >= 8 }?.minByOrNull { it.upper * 100 + it.lower }
                        ?.let { request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                    session.setRepeatingRequest(request.build(), null, null)
                } catch (e: Exception) { fail("Capture request", e) }
            }
            override fun onConfigureFailed(session: CameraCaptureSession) = fail("Front camera rejected the video stream")
        }, Handler(app.mainLooper))
    }

    // QR orientation is handled by the decoder. Copy only the Y plane, stripping row padding.
    private fun luminance(frame: Image): ByteArray {
        val plane = frame.planes[0]
        val bytes = plane.buffer.duplicate()
        val size = frame.width * frame.height
        if (luma.size != size) luma = ByteArray(size)
        repeat(frame.height) { row ->
            bytes.position(row * plane.rowStride)
            bytes.get(luma, row * frame.width, frame.width)
        }
        return luma
    }

    private fun analyze(bitmap: Bitmap, now: Long) {
        val result = BitmapImageBuilder(bitmap).build().use { recognizer!!.recognizeForVideo(it, now) }
        val points = result.landmarks().firstOrNull()
        val label = result.gestures().firstOrNull()?.firstOrNull()
        val hand = if (points != null && points.size == 21) {
            val palm = points[9]
            val wrist = points[0]
            // Check the four finger tips against their middle joints when the classifier is uncertain.
            val span = hypot(palm.x()-wrist.x(), palm.y()-wrist.y())
            fun reach(i: Int) = hypot(points[i].x()-wrist.x(), points[i].y()-wrist.y())
            val score = label?.score() ?: 0f
            val fallback = if (score < 0.68f || label?.categoryName() == "None") {
                fun extended(i: Int) = reach(i) > reach(i-2) + span * 0.25f && reach(i) > span * 1.35f
                fun folded(i: Int) = reach(i) < reach(i-2) && reach(i) < span * 1.25f
                when {
                    extended(8) && extended(12) && extended(16) && extended(20) -> "Open_Palm"
                    extended(8) && extended(12) && folded(16) && folded(20) &&
                        hypot(points[8].x()-points[12].x(), points[8].y()-points[12].y()) > span*0.38f -> "Victory"
                    folded(8) && folded(12) && folded(16) && folded(20) && reach(4) < span*1.25f -> "Closed_Fist"
                    else -> null
                }
            } else null
            HandCommands.Hand(fallback ?: label?.categoryName().orEmpty(), if (fallback != null) 0.7f else score,
                1f - (palm.x()+wrist.x())/2, (palm.y()+wrist.y())/2,
                span)
        } else null
        val action = gate.accept(hand, now)
        val prompt = gate.prompt
        if (action != null || prompt != lastPrompt) {
            lastPrompt = prompt
            val appKey = gate.appKey
            app.mainExecutor.execute {
                if (!stopped && (action == null || SystemClock.elapsedRealtime() - now < 900)) onResult(prompt,action,appKey,null)
            }
        }
    }

    fun close() {
        if (stopped) return
        stopped = true
        camera?.close()
        worker.post {
            try {
                reader?.close()
                recognizer?.close()
            } finally { thread.quitSafely() }
        }
    }

    /** Read strided YUV planes directly. Limit the RGB image to about 320 px on its long side. */
    private class FrameConverter(width: Int, height: Int, private val rotation: Int) {
        private val step = (width / 320).coerceAtLeast(1)
        private val w = width / step
        private val h = height / step
        private val pixels = IntArray(w*h)
        fun convert(frame: Image): Bitmap {
            val (y, u, v) = frame.planes
            val yb = y.buffer
            val ub = u.buffer
            val vb = v.buffer
            for (row in 0 until h) {
                val dy = row * step
                val yBase = dy * y.rowStride
                val uBase = (dy/2) * u.rowStride
                val vBase = (dy/2) * v.rowStride
                for (col in 0 until w) {
                    val dx = col * step
                    val luma = 298 * ((yb.get(yBase + dx*y.pixelStride).toInt() and 255) - 16)
                    val a = (ub.get(uBase + dx/2*u.pixelStride).toInt() and 255) - 128
                    val b = (vb.get(vBase + dx/2*v.pixelStride).toInt() and 255) - 128
                    val red = ((luma+409*b+128) shr 8).coerceIn(0,255)
                    val green = ((luma-100*a-208*b+128) shr 8).coerceIn(0,255)
                    val blue = ((luma+516*a+128) shr 8).coerceIn(0,255)
                    val i = when (rotation) {
                        90 -> col*h + h-1-row
                        180 -> (h-1-row)*w + w-1-col
                        270 -> (w-1-col)*h + row
                        else -> row*w + col
                    }
                    pixels[i] = (255 shl 24) or (red shl 16) or (green shl 8) or blue
                }
            }
            val portrait = rotation % 180 != 0
            return Bitmap.createBitmap(pixels, if (portrait) h else w, if (portrait) w else h, Bitmap.Config.ARGB_8888)
        }
    }
}

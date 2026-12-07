package com.retro.launcher.core

import android.os.Handler
import android.os.Looper
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Single lazily created background executor with 10s core thread timeout.
 * No work runs when idle or when the screen is off.
 */
object BgExecutor {
    private val mainHandler = Handler(Looper.getMainLooper())

    private val executor: ThreadPoolExecutor by lazy {
        ThreadPoolExecutor(
            1,
            1,
            10L,
            TimeUnit.SECONDS,
            LinkedBlockingQueue(),
        ) { r ->
            Thread(r, "rl-worker").apply { isDaemon = true }
        }.apply {
            allowCoreThreadTimeOut(true)
        }
    }

    fun execute(block: () -> Unit) {
        executor.execute(block)
    }

    fun postMain(block: () -> Unit) {
        mainHandler.post(block)
    }
}

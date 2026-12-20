package com.retro.launcher.core

import kotlin.math.abs
import kotlin.math.hypot

/** Coordinates are normalized, upright and mirrored like a selfie preview. */
internal class HandCommands(private val bindings: Map<String, String> = defaults) {
    enum class Action(val label: String) {
        NEXT("Next page"), PREVIOUS("Previous page"), APPS("Apps"), SEARCH("Search"),
        HOME("First page"), SETTINGS("Settings"), INSIGHTS("Insights"), STOP("Stop HAND"), APP("Open app")
    }
    companion object {
        const val IDLE_MS = 12_000L
        val poses = linkedMapOf("Victory" to "V sign", "Closed_Fist" to "Fist", "Thumb_Up" to "Thumb up",
            "Thumb_Down" to "Thumb down", "Pointing_Up" to "Point up", "ILoveYou" to "I love you")
        val gestures = linkedMapOf("left" to "Swipe left", "right" to "Swipe right",
            "up" to "Swipe up", "down" to "Swipe down") + poses
        val defaults = mapOf("left" to "NEXT", "right" to "PREVIOUS", "up" to "APPS",
            "Victory" to "SEARCH", "Closed_Fist" to "HOME")
        fun title(key: String) = key.split("+").joinToString(" then ") { gestures[it] ?: it }
        fun action(value: String?) = if (value?.contains('/') == true) Action.APP else
            Action.entries.firstOrNull { it != Action.APP && it.name == value }
    }
    var appKey: String? = null
        private set
    private val prefixes = bindings.keys.filter { '+' in it }.map { it.substringBefore('+') }.toSet()
    private var prefix: String? = null
    data class Hand(val pose: String, val score: Float, val x: Float, val y: Float, val span: Float)

    private val allowed = poses.keys + "Open_Palm"
    val tracking get() = anchor != null
    val prompt get() = when {
        releaseRequired -> "LOWER"
        prefix != null -> "NEXT"
        ready -> "READY"
        tracking -> "HOLD"
        else -> "PALM"
    }
    private var anchor: Hand? = null
    private var previous: Hand? = null
    private var since = 0L
    private var last = 0L
    private var lastStrong = 0L
    private var poseSince = 0L
    private var samples = 0
    private var pose = ""
    private var releaseRequired = false
    private var emptySince = -1L
    var ready = false
        private set

    private fun reset() {
        prefix = null
        anchor = null
        previous = null
        samples = 0
        pose = ""
        ready = false
    }

    fun accept(hand: Hand?, now: Long): Action? {
        if (now - last > 550 || now < last) {
            reset()
            emptySince = -1
        }
        last = now
        if (releaseRequired) {
            if (hand != null) emptySince = -1L
            else if (emptySince < 0) emptySince = now
            else if (now - emptySince >= 350) releaseRequired = false
            return null
        }
        if (hand == null && tracking && now - lastStrong <= 300) return null
        if (hand == null || hand.span !in 0.048f..0.60f ||
            hand.x !in 0.04f..0.96f || hand.y !in 0.04f..0.96f) {
            reset()
            return null
        }
        // Fingers naturally pass through an unclassified pose while folding.
        if (hand.score !in 0.68f..1f || hand.pose !in allowed) {
            if (now - lastStrong > 400) reset()
            samples = 0
            pose = ""
            return null
        }
        lastStrong = now
        val prior = previous
        if (prior != null && (hypot(hand.x-prior.x,hand.y-prior.y) > 0.38f ||
                hand.span / prior.span !in 0.60f..1.65f)) reset()
        previous = hand
        val start = anchor
        if (!ready) {
            if (hand.pose != "Open_Palm") {
                reset()
                return null
            }
            if (start == null || hypot(hand.x-start.x,hand.y-start.y) > 0.09f) {
                anchor = hand
                since = now
                samples = 1
            } else if (++samples >= 3 && now - since >= 380) {
                ready = true
                anchor = hand
                since = now
                samples = 0
                pose = hand.pose
            }
            return null
        }
        if (start == null || now - since > 3500 || hand.span / start.span !in 0.63f..1.5f) {
            reset()
            return null
        }
        val dx = hand.x - start.x
        val dy = hand.y - start.y
        if (hand.pose != pose) {
            pose = hand.pose
            poseSince = now
            samples = 0
        }
        samples++
        val key = when {
            pose == "Open_Palm" && prefix == null && samples >= 2 && abs(dx) >= 0.18f && abs(dy) < 0.12f ->
                if (dx < 0) "left" else "right"
            pose == "Open_Palm" && prefix == null && samples >= 2 && abs(dy) >= 0.16f && abs(dx) < 0.12f ->
                if (dy < 0) "up" else "down"
            pose in poses && samples >= 4 && now - poseSince >= 360 && hypot(dx,dy) < 0.16f -> {
                val first = prefix
                if (first == null && pose in prefixes) {
                    prefix = pose
                    since = now
                    return null
                }
                if (first == pose) return null
                if (first == null) pose else "$first+$pose"
            }
            else -> return null
        }
        val target = bindings[key]
        val action = action(target)
        appKey = target.takeIf { action == Action.APP }
        reset()
        releaseRequired = true
        emptySince = -1L
        return action
    }
}

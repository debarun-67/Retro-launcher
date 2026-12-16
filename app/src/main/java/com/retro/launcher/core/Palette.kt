package com.retro.launcher.core

import kotlin.math.pow

data class Palette(val background: Int, val foreground: Int, val accent: Int) {
    fun encode() = listOf(background, foreground, accent).joinToString(",") { hex(it) }
    fun readable() = contrast(background, foreground) >= 4.5 && contrast(background, accent) >= 3.0

    companion object {
        fun hex(color: Int) = (color and 0xffffff).toString(16).padStart(6, '0').uppercase()
        fun parse(raw: String?): Palette? {
            val parts = raw?.split(',') ?: return null
            if (parts.size != 3 || parts.any { !it.matches(Regex("[0-9a-fA-F]{6}")) }) return null
            val rgb = parts.map { it.toInt(16) or 0xff000000.toInt() }
            return Palette(rgb[0], rgb[1], rgb[2])
        }

        private fun luma(c: Int): Double {
            fun channel(shift: Int): Double {
                val v = ((c ushr shift) and 255) / 255.0
                return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return channel(16) * 0.2126 + channel(8) * 0.7152 + channel(0) * 0.0722
        }

        private fun contrast(a: Int, b: Int): Double {
            val x = luma(a)
            val y = luma(b)
            return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
        }
    }
}

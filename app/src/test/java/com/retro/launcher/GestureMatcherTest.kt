package com.retro.launcher

import com.retro.launcher.core.DrawGestureRecognizer as G
import com.retro.launcher.core.DrawGestureRecognizer.Sensitivity
import com.retro.launcher.core.DrawGestureRecognizer.StrokePt
import com.retro.launcher.core.LetterSamples
import org.junit.Assert.*
import org.junit.Test

class GestureMatcherTest {
    private fun path(vararg xy: Int) = xy.toList().chunked(2).map { StrokePt(it[0].toFloat(), it[1].toFloat()) }

    @Test fun alphabetHandlesReversedInkAndUnevenScale() {
        val failures = mutableListOf<String>()
        val samples = LetterSamples.all()
        assertEquals(('A'..'Z').map { it.toString() }.toSet(), samples.map { it.first }.toSet())
        for ((key, shape) in samples) {
            val changed = shape.reversed().map { line ->
                line.reversed().map { StrokePt(25 + it.x*220 + it.y*6, 50 + it.y*250) }
            }
            val result = G.recognize(changed)?.letter
            if (result != key) failures.add("$key -> $result")
        }
        assertTrue(failures.toString(), failures.isEmpty())
    }

    @Test fun customSignPreservesPenLiftsAndRejectsMisplacedParts() {
        val check = path(0,100,60,180,240,0)
        val bar = path(40,215,230,215)
        val samples = mapOf("GO" to G.encodeStrokes(listOf(check,bar)))
        for (level in Sensitivity.entries) {
            val changed = listOf(path(236,220,47,218),path(250,0,65,177,0,94))
            assertEquals("GO",G.recognize(changed,samples.keys,samples,sensitivity=level)?.letter)
            assertNull(G.recognize(listOf(check,path(0,0,210,0)),samples.keys,samples,sensitivity=level))
            assertNull(G.recognize(listOf(check,check),samples.keys,samples,sensitivity=level))
        }
    }

    @Test fun rejectNoiseAtEveryLevel() {
        val negatives = listOf(
            path(0,0,200,0,200,200,0,200,0,0),
            path(100,0,200,200,0,200,100,0),
            path(200,0,0,100,200,200),
            path(0,0,20,70,0,140,20,210,0,280),
            path(0,0,30,10,50,5,72,11,99,0,125,16,145,0),
            path(0,0,100,30,169,0,240,38,309,3),
            path(0,250,240,30,0,80,180,250,80,0,30,240,250,140),
            path(0,0,65,77,150,150,219,208),
            path(120,200,121,199),path(0,0,0,0),
            path(0,0,45,0,5,3,70,4,10,6,90,8),
            path(0,0,300,300,0,300,300,0,0,0)
        )
        for (level in Sensitivity.entries) for (negative in negatives) {
            assertNull("$level $negative",G.recognize(listOf(negative),sensitivity=level))
        }
    }

    @Test fun sensitivityIsOrderedAndMakesADifference() {
        val levels = mutableSetOf<Int>()
        for (shift in 0..120 step 3) {
            val input = listOf(path(0,0,70,245,145+shift,70,218,250,300,8))
            val matches = Sensitivity.entries.map { G.recognize(input,sensitivity=it)?.letter }
            assertTrue(matches.toString(),matches.all { it == null || it == "W" })
            val count = matches.count { it != null }
            assertTrue(matches.take(count).none { it == null })
            levels.add(count)
        }
        assertTrue(levels.toString(),levels.containsAll(listOf(1,2,3)))
    }

    @Test fun olderSixteenPointRecordingsStillWork() {
        val sign = path(0,100,70,180,300,0)
        val old = G.resample(sign,16).joinToString(";") { "${(it.x*3).toInt()},${(it.y*3).toInt()}" }
        assertEquals("YES",G.recognize(listOf(sign),setOf("YES"),mapOf("YES" to old))?.letter)
    }

    @Test fun shortcutsDoNotMakeAmbiguousDrawingsWin() {
        val first = path(0,95,60,180,260,0)
        val second = path(0,97,62,179,260,0)
        val templates = mutableMapOf("A1" to G.encodeStrokes(listOf(first)))
        assertEquals("A1", G.recognize(listOf(first), setOf("A1"), templates)?.letter)
        templates["A2"] = G.encodeStrokes(listOf(second))
        for (level in Sensitivity.entries) {
            assertNull(G.recognize(listOf(first),setOf("A1"),templates,sensitivity=level))
        }
    }

    @Test fun detachedStrokesAndExtraInk() {
        val w = listOf(path(10,20,76,290),path(71,286,145,94),
            path(147,96,220,280),path(224,289,294,17))
        assertEquals("W",G.recognize(w)?.letter)
        assertTrue(G.shouldWaitForExtendedStroke(w.take(3),setOf("W"), emptyMap()))
        assertNull(G.recognize(w + listOf(path(0,75,260,75))))
        val noisy = path(0,0,100,80,0,0,200,0)
        assertEquals(0,G.isHorizontalPageSwipe(noisy,100f))
    }

    @Test fun penSpeedDoesNotChangeTheResult() {
        val slow = (0..100).map { StrokePt(0f,it*2f) } + path(40,200,160,200)
        for (level in Sensitivity.entries) {
            assertEquals("L",G.recognize(listOf(slow),sensitivity=level)?.letter)
        }
    }
}

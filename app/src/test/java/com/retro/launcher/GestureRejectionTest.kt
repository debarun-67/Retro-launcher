package com.retro.launcher

import com.retro.launcher.core.DrawGestureRecognizer as Gestures
import com.retro.launcher.core.DrawGestureRecognizer.StrokePt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureRejectionTest {
    private fun stroke(vararg coordinates: Int) = coordinates.toList().chunked(2).map {
        StrokePt(it[0].toFloat(), it[1].toFloat())
    }

    private val check = stroke(0, 100, 70, 180, 300, 0)
    private val encoded = Gestures.encodeStrokes(listOf(check))

    @Test fun rejectsNearTiesEvenWhenOnlyOneIsAssigned() {
        val similar = stroke(0, 100, 75, 178, 300, 0)
        val shapes = mapOf("YES" to encoded, "GO" to Gestures.encodeStrokes(listOf(similar)))
        assertNull(Gestures.recognize(listOf(check), setOf("YES"), shapes))
        assertNull(Gestures.recognize(listOf(check), setOf("GO"), shapes))
    }

    @Test fun acceptsTranslatedScaledAndSlightlyImperfectSign() {
        val shifted = stroke(40, 250, 190, 405, 640, 50)
        val shapes = mapOf("YES" to Gestures.appendCustomInstance(encoded, encoded))
        assertEquals("YES", Gestures.recognize(listOf(shifted), setOf("YES"), shapes)?.letter)
        assertEquals("YES", Gestures.recognize(listOf(shifted.reversed()), setOf("YES"), shapes)?.letter)
    }

    @Test fun rejectsIncompleteAndUnrelatedMarks() {
        val shapes = mapOf("YES" to encoded)
        for (mark in listOf(
            stroke(0, 0, 2, 22),
            stroke(0, 0, 45, 200),
            stroke(0, 100, 70, 180),
            stroke(0, 0, 300, 300, 0, 150, 280, 40, 10, 200, 100, 0),
        )) {
            assertNull(Gestures.recognize(listOf(mark), setOf("YES", "I"), shapes))
        }
    }

    @Test fun waitsForFinalStrokeAndRejectsMissingPartOfCustomSign() {
        val extra = stroke(100, 200, 300, 200)
        val shapes = mapOf("DONE" to Gestures.encodeStrokes(listOf(check, extra)), "YES" to encoded)
        assertTrue(Gestures.shouldWaitForExtendedStroke(listOf(check), shapes.keys, shapes))
        assertEquals("DONE", Gestures.recognize(listOf(check, extra), shapes.keys, shapes)?.letter)
        assertNull(Gestures.recognize(listOf(check), setOf("DONE"), shapes - "YES"))
    }

    @Test fun closedShapesAllowDifferentStartingCorners() {
        val triangle = stroke(150, 0, 300, 240, 0, 240, 150, 0)
        val redrawn = stroke(5, 235, 300, 240, 155, 5, 0, 230)
        val saved = mapOf("TRI" to Gestures.encodeStrokes(listOf(triangle)))
        assertEquals("TRI", Gestures.recognize(listOf(redrawn), saved.keys, saved)?.letter)
    }

    @Test fun circleCanStartOnTheSide() {
        val circle = stroke(200, 100, 170, 170, 100, 200, 30, 170, 0, 100, 30, 30, 100, 0, 170, 30, 200, 100)
        assertEquals("O", Gestures.recognize(listOf(circle))?.letter)
    }

    @Test fun crossbarsCanBeDrawnInEitherOrder() {
        val t = listOf(stroke(100, 200, 100, 0), stroke(0, 0, 200, 0))
        val h = listOf(stroke(0, 0, 0, 250), stroke(190, 0, 190, 250), stroke(0, 125, 190, 125))
        val x = listOf(stroke(0, 0, 200, 200), stroke(0, 200, 200, 0))
        for ((letter, shape) in mapOf("T" to t, "H" to h, "X" to x)) {
            assertEquals(letter, Gestures.recognize(shape)?.letter)
            assertEquals(letter, Gestures.recognize(shape.reversed())?.letter)
        }
    }

    @Test fun savedCheckAllowsHandwritingVariation() {
        val wider = stroke(0, 65, 83, 130, 300, 0)
        assertEquals("YES", Gestures.recognize(listOf(wider), setOf("YES"), mapOf("YES" to encoded))?.letter)
    }

    @Test fun defaultLettersTolerateDifferentProportions() {
        val samples = listOf(
            "W" to stroke(0, 0, 60, 300, 130, 90, 190, 300, 250, 0),
            "W" to stroke(0, 0, 70, 170, 155, 42, 230, 170, 300, 0),
            "C" to stroke(145, 20, 60, 0, 5, 85, 0, 200, 55, 290, 145, 265),
            "P" to stroke(0, 300, 0, 0, 105, 5, 140, 75, 115, 145, 0, 150),
            "I" to stroke(0, 0, 8, 80, 2, 150, 15, 230)
        )
        for ((letter, sample) in samples) {
            assertEquals(sample.toString(), letter, Gestures.recognize(listOf(sample))?.letter)
        }
    }
}

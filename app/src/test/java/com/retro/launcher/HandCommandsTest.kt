package com.retro.launcher

import com.retro.launcher.core.HandCommands
import com.retro.launcher.core.HandCommands.Action
import com.retro.launcher.core.HandCommands.Hand
import org.junit.Assert.*
import org.junit.Test

class HandCommandsTest {
    private val gate = HandCommands()
    private val palm = Hand("Open_Palm",0.95f,0.5f,0.55f,0.16f)
    private var time = 0L
    private fun frame(hand: Hand?, delay: Long = 150): Action? {
        time += delay
        return gate.accept(hand,time)
    }
    private fun arm() {
        repeat(5) { assertNull(frame(palm)) }
        assertTrue(gate.ready)
    }
    private fun release() {
        repeat(5) { assertNull(frame(null)) }
    }

    @Test fun requiresStablePalmAndReleaseBetweenCommands() {
        arm()
        assertNull(frame(palm.copy(x=0.36f)))
        assertEquals(Action.NEXT, frame(palm.copy(x=0.24f)))
        repeat(10) { assertNull(frame(palm)) }
        assertFalse(gate.ready)
        release()
        arm()
        assertNull(frame(palm.copy(x=0.63f)))
        assertEquals(Action.PREVIOUS, frame(palm.copy(x=0.76f)))
        release()
        arm()
        assertNull(frame(palm.copy(y=0.44f)))
        assertEquals(Action.APPS, frame(palm.copy(y=0.31f)))
    }

    @Test fun holdsRequireArmingAndMultipleFrames() {
        for ((pose, action) in listOf("Victory" to Action.SEARCH, "Closed_Fist" to Action.HOME)) {
            val target = palm.copy(pose=pose)
            repeat(6) { assertNull(frame(target)) }
            arm()
            assertNull(frame(palm.copy(pose="None",score=0.4f)))
            repeat(3) { assertNull(frame(target)) }
            assertEquals(action,frame(target))
            release()
        }
    }

    @Test fun rejectsPassingHandsJitterStaleFramesAndLowScores() {
        for (i in 1..9) assertNull(frame(palm.copy(x=i/10f)))
        repeat(8) { assertNull(frame(palm.copy(score=0.6f))) }
        repeat(8) { assertNull(frame(palm.copy(span=0.03f))) }
        assertFalse(gate.ready)
        arm()
        repeat(8) { assertNull(frame(palm.copy(x=if (it%2==0) 0.46f else 0.55f))) }
        assertNull(frame(palm.copy(x=0.15f),600))
        assertFalse(gate.ready)
        release()
        arm()
        assertNull(frame(palm.copy(x=0.04f)))
        assertFalse(gate.ready)
    }

    @Test fun diagonalMotionAndLatePosesDoNotNavigate() {
        arm()
        assertNull(frame(palm.copy(x=0.37f,y=0.42f)))
        assertNull(frame(palm.copy(x=0.23f,y=0.27f)))
        release()
        arm()
        repeat(20) { assertNull(frame(palm)) }
        repeat(6) { assertNull(frame(palm.copy(pose="Victory"))) }
    }

    @Test fun smallPalmAndBriefTrackingLossStillAllowSwipe() {
        val small = palm.copy(span=0.06f,score=0.72f)
        repeat(4) { frame(small,180) }
        assertEquals("READY",gate.prompt)
        assertNull(frame(null,130))
        assertNull(frame(small.copy(x=0.24f),130))
        assertEquals(Action.NEXT,frame(small.copy(x=0.21f),130))
        assertEquals("LOWER",gate.prompt)
    }
}

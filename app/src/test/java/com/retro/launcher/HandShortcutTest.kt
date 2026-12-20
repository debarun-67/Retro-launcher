package com.retro.launcher

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.retro.launcher.core.HandCommands
import com.retro.launcher.core.HandCommands.Action
import com.retro.launcher.core.HandCommands.Hand
import com.retro.launcher.core.QrTrigger
import org.junit.Assert.*
import org.junit.Test

class HandShortcutTest {
    private fun armed(vararg pairs: Pair<String,String>): HandCommands {
        val gate = HandCommands(mapOf(*pairs))
        repeat(4) {
            assertNull(gate.accept(Hand("Open_Palm",0.98f,0.5f,0.5f,0.2f),it*250L))
        }
        assertTrue(gate.ready)
        return gate
    }

    private fun hold(gate: HandCommands, pose: String, start: Long): Action? {
        val sample = Hand(pose,0.92f,0.51f,0.5f,0.2f)
        repeat(3) { assertNull(gate.accept(sample,start+it*140)) }
        return gate.accept(sample,start+420)
    }

    @Test fun remapsAndDisablesCommands() {
        assertEquals(Action.STOP,hold(armed("Victory" to "STOP"),"Victory",1150))
        assertNull(hold(armed(),"Victory",1150))
        assertEquals(Action.APPS,hold(armed("Pointing_Up" to "APPS"),"Pointing_Up",1150))
    }

    @Test fun sequenceNeedsBothPosesAndNeverFallsThroughToSingle() {
        val gate = armed("Thumb_Up+Victory" to "demo/Launcher","Victory" to "SEARCH")
        assertNull(hold(gate,"Thumb_Up",1150))
        assertEquals(Action.APP,hold(gate,"Victory",1750))
        assertEquals("demo/Launcher",gate.appKey)
        val wrong = armed("Thumb_Up+Victory" to "HOME","Closed_Fist" to "SEARCH")
        assertNull(hold(wrong,"Thumb_Up",1150))
        assertNull(hold(wrong,"Closed_Fist",1750))
    }

    @Test fun twoMatchingQrFramesRequired() {
        val code = "upi://pay?pa=demo%40example&pn=Test"
        val matrix = QRCodeWriter().encode(code,BarcodeFormat.QR_CODE,320,320)
        val bytes = ByteArray(320*320) { if (matrix[it%320,it/320]) 0 else -1 }
        val gate = QrTrigger(true)
        assertFalse(gate.scan(bytes,320,320,100))
        assertNull(gate.paymentUri)
        assertTrue(gate.scan(bytes,320,320,420))
        assertEquals(code, gate.paymentUri)
        assertFalse(gate.scan(ByteArray(bytes.size),320,320,740))
        for (bad in listOf("https://example.org","upi://pay?pa=","upi://pay.example.org?pa=x","intent://pay?pa=x")) {
            assertFalse(gate.accept(bad,1000))
            assertFalse(gate.accept(bad,1400))
        }
    }

    @Test fun anyCodeStillRejectsStaleOrDifferentFrames() {
        val gate = QrTrigger(false)
        assertFalse(gate.accept("a",0))
        assertFalse(gate.accept("b",300))
        assertFalse(gate.accept("b",2000))
        assertTrue(gate.accept("b",2300))
    }

    @Test fun onlyUnambiguousPaymentLinksAreForwarded() {
        val gate = QrTrigger(false)
        val pay = "upi://pay?pa=demo@bank&pn=Shop%20Name&am=25.50&cu=INR&tr=123"
        assertFalse(gate.accept(pay,0))
        assertTrue(gate.accept(pay,300))
        assertEquals(pay,gate.paymentUri)
        for (suffix in listOf("&pa=other@bank", "&AM=5", "#fragment", "&tn=%00")) {
            assertFalse(gate.accept(pay+suffix,600))
            assertFalse(gate.accept(pay+suffix,900))
            assertNull(gate.paymentUri)
        }
        assertFalse(gate.accept("https://example.org",1200))
        assertTrue(gate.accept("https://example.org",1500))
        assertNull(gate.paymentUri)
    }
}

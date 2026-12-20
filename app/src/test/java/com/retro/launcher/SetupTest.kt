package com.retro.launcher

import com.retro.launcher.core.LauncherBackup
import com.retro.launcher.core.Palette
import com.retro.launcher.core.DrawGestureRecognizer as Gestures
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class SetupTest {
    private val values = mapOf(
        "theme" to "palette_2", "palette_2" to "131313,FEFEFE,FF721A", "home_page_count" to 4,
        "home_apps_p_3" to "a/b\nc/d", "hidden_apps" to setOf("a/b", "c/d"), "app_drawer_enabled" to false,
        "gesture_sensitivity" to 2, "draw_custom_templates" to "x".repeat(70000), "widget_note" to "কাজ 🗒"
    )
    private fun encode(settings: Map<String, *>, photo: ByteArray? = null): ByteArray {
        val buffer = ByteArrayOutputStream()
        LauncherBackup.write(buffer, settings, photo)
        return buffer.toByteArray()
    }

    @Test fun portableSettingsRoundTripAndPrivateHistoryIsOmitted() {
        val raw = encode(values + mapOf("focus_code" to "1234", "weather_lat" to 1f,
            "steps_today" to 20L, "notif_daily_history" to "test", "search_files" to true))
        assertEquals(values, LauncherBackup.read(raw.inputStream()).values)
    }

    @Test fun photoRoundTrip() {
        val picture = ByteArray(2048) { it.toByte() }
        val raw = encode(values + ("home_style" to "photo"), picture)
        assertArrayEquals(picture, LauncherBackup.read(raw.inputStream()).photo)
    }

    @Test fun damagedBackupsFailBeforeApply() {
        val raw = encode(values)
        val damaged = raw.clone()
        damaged[300] = 1
        for (b in listOf(damaged, raw.copyOf(50), raw + 9.toByte(), byteArrayOf(),
                encode(mapOf("home_page_count" to 200)))) {
            assertTrue(runCatching { LauncherBackup.read(b.inputStream()) }.isFailure)
        }
    }

    @Test fun editorValidatesPaletteContrast() {
        val mix = Palette.parse("131313,FEFEFE,FF721A")!!
        assertTrue(mix.readable())
        assertEquals(mix, Palette.parse(mix.encode()))
        assertNull(Palette.parse("000000,ffffff,INVALID"))
        assertFalse(mix.copy(accent = mix.background).readable())
    }

    @Test fun strictDrawingRejectsNearTiesButAcceptsOneGoodRecording() {
        fun sample(x: Float) = listOf(listOf(Gestures.StrokePt(0f, 100f),
            Gestures.StrokePt(x, 200f), Gestures.StrokePt(300f, 0f)))
        val one = mapOf("YES" to Gestures.encodeStrokes(sample(65f)))
        val both = one + ("GO" to Gestures.encodeStrokes(sample(69f)))
        assertNull(Gestures.recognize(sample(64f), both.keys, both, strict = true))
        assertEquals("YES", Gestures.recognize(sample(64f), one.keys, one, strict = true)?.letter)
    }
}

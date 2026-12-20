package com.retro.launcher

import com.retro.launcher.core.ColorMath
import com.retro.launcher.core.DrawGestureRecognizer
import com.retro.launcher.core.HomeDesign
import com.retro.launcher.core.HomeStyles
import com.retro.launcher.core.IconStyle
import com.retro.launcher.core.Icons
import com.retro.launcher.core.SunCalc
import com.retro.launcher.core.TabReorderMath
import com.retro.launcher.core.TempUnit
import com.retro.launcher.core.Theme
import com.retro.launcher.core.ThemeCatalog
import com.retro.launcher.core.WidgetCodec
import com.retro.launcher.core.WidgetPlacement
import com.retro.launcher.core.WidgetSize
import com.retro.launcher.data.AppFolders
import com.retro.launcher.data.BatteryHistoryMath
import com.retro.launcher.data.DrawActionCatalog
import com.retro.launcher.data.FileSearchFormat
import com.retro.launcher.data.HealthData
import com.retro.launcher.data.HomeTabFilter
import com.retro.launcher.data.InsightsMath
import com.retro.launcher.data.MediaSessionRules
import com.retro.launcher.data.StatusFormat
import com.retro.launcher.data.WeatherCondition
import com.retro.launcher.data.WeatherFormat
import com.retro.launcher.data.Zones
import com.retro.launcher.ui.drawer.DrawerIndexMath
import com.retro.launcher.ui.home.HomeLayoutMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CoreLogicTest {
    @Test fun studioDesignsCanBeSelectedIndependently() {
        val themes = ThemeCatalog.studioThemes
        assertEquals(10, themes.size)
        assertEquals(10, themes.distinctBy { it.homeDesign }.size)
        assertEquals(10, themes.distinctBy { it.pairedBackdropId }.size)
        for (theme in themes) {
            assertTrue(theme.homeDesign.isStudio && theme.homeDesign.usesSignatureHeader)
            assertEquals(theme.homeDesign, ThemeCatalog.resolveHomeDesign(theme.id, "auto"))
            assertEquals(theme.homeDesign, HomeDesign.fromKey(theme.homeDesign.key))
            assertEquals(theme.pairedBackdropId, HomeStyles.find(theme.pairedBackdropId).id)
            assertEquals(HomeDesign.POSTER, ThemeCatalog.resolveHomeDesign(theme.id, "poster"))
        }
        for (icon in IconStyle.entries) assertEquals(icon, IconStyle.fromKey(icon.key))
    }


    @Test
    fun sunCalc_kolkataDecDayAndNight() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val noon = Calendar.getInstance(ist).apply {
            set(2026, Calendar.DECEMBER, 6, 12, 0, 0)
        }.timeInMillis
        val night = Calendar.getInstance(ist).apply {
            set(2026, Calendar.DECEMBER, 6, 20, 54, 0)
        }.timeInMillis
        val dawn = Calendar.getInstance(ist).apply {
            set(2026, Calendar.DECEMBER, 6, 4, 30, 0)
        }.timeInMillis

        assertTrue(SunCalc.isDaylight(22.57, 88.36, noon, ist))
        assertFalse(SunCalc.isDaylight(22.57, 88.36, night, ist))
        assertFalse(SunCalc.isDaylight(22.57, 88.36, dawn, ist))
    }

    @Test
    fun sunCalc_newYorkWrapAroundUtcMidnight() {
        val ny = TimeZone.getTimeZone("America/New_York")
        val afternoon = Calendar.getInstance(ny).apply {
            set(2026, Calendar.JUNE, 21, 16, 0, 0)
        }.timeInMillis
        val lateNight = Calendar.getInstance(ny).apply {
            set(2026, Calendar.JUNE, 21, 23, 30, 0)
        }.timeInMillis

        assertTrue(SunCalc.isDaylight(40.71, -74.00, afternoon, ny))
        assertFalse(SunCalc.isDaylight(40.71, -74.00, lateNight, ny))
    }

    @Test
    fun themeTransform_zeroIsExactIdentity() {
        val sample = 0xFFB8BAAD.toInt()
        assertEquals(sample, ColorMath.transform(sample, false, 0, 0))
        val bg = 0xFF393938.toInt()
        assertEquals(bg, ColorMath.transform(bg, false, 0, 0))
    }

    @Test
    fun themeTransform_contrastWidensGapAndTintWarms() {
        val bg = 0xFF393938.toInt()
        val fg = 0xFFB8BAAD.toInt()
        val bgC = ColorMath.transform(bg, false, 0, 10)
        val fgC = ColorMath.transform(fg, false, 0, 10)
        // Red channel difference increases with contrast
        val origDiff = ((fg shr 16) and 0xFF) - ((bg shr 16) and 0xFF)
        val newDiff = ((fgC shr 16) and 0xFF) - ((bgC shr 16) and 0xFF)
        assertTrue(newDiff > origDiff)

        val fgT = ColorMath.transform(fg, false, 10, 0)
        val r = (fgT shr 16) and 0xFF
        val b = fgT and 0xFF
        assertTrue(r > b)
    }

    @Test
    fun zones_cityNames() {
        assertEquals("KOLKATA", Zones.cityFromZoneId("Asia/Kolkata"))
        assertEquals("KOLKATA", Zones.cityFromZoneId("Asia/Calcutta"))
        assertEquals("NEW YORK", Zones.cityFromZoneId("America/New_York"))
    }

    @Test
    fun icons_allCorePackagesMappedAnd12Rows() {
        val expected = mapOf(
            "com.android.vending" to "play_store",
            "com.google.android.deskclock" to "clock",
            "com.android.settings" to "settings",
            "com.sec.android.app.shealth" to "heart",
            "com.openai.chatgpt" to "sparkle",
            "in.org.npci.upiapp" to "bhim",
            "com.google.android.apps.docs.editors.docs" to "docs",
            "com.google.android.gm" to "mail",
            "com.zoho.mail" to "mail",
            "com.sec.android.app.popupcalculator" to "calculator",
            "com.samsung.android.calendar" to "calendar",
            "com.google.android.apps.youtube.music" to "music",
            "com.sec.android.app.sbrowser" to "globe",
            "com.sec.android.gallery3d" to "gallery",
            "com.sec.android.app.camera" to "camera",
        )
        for ((pkg, iconId) in expected) {
            assertEquals(iconId, Icons.resolveIconId(pkg, "", null))
            val icon = Icons.get(iconId)
            assertNotNull(icon)
            assertEquals(12, icon!!.grid.size)
        }
        assertEquals("notes", Icons.resolveIconId("com.google.android.keep", "Keep Notes", null))
        assertEquals("gamepad", Icons.resolveIconId("com.retroarch", "RetroArch", null))
        assertEquals("code", Icons.resolveIconId("com.github.android", "GitHub", null))
        assertEquals("bank", Icons.resolveIconId("in.co.hdfcbank", "HDFC Bank", null))
        assertTrue(Icons.all().size >= 40)
        for (ic in Icons.all()) {
            assertEquals(12, ic.grid.size)
        }

        assertEquals(HomeDesign.TERMINAL, ThemeCatalog.resolveHomeDesign("terminal", "auto"))
        assertEquals(HomeDesign.BLUEPRINT, ThemeCatalog.resolveHomeDesign("cobalt", null))
        assertEquals(HomeDesign.CRT_BEZEL, ThemeCatalog.resolveHomeDesign("phosphor", "auto"))
        assertEquals(HomeDesign.TEXT_ONLY, ThemeCatalog.resolveHomeDesign("indigo", "auto"))
        assertEquals(HomeDesign.TELETEXT, ThemeCatalog.resolveHomeDesign("color", "auto"))
        assertEquals(HomeDesign.SPLIT_DECK, ThemeCatalog.resolveHomeDesign("backlight", "auto"))
        assertEquals(HomeDesign.DASHBOARD, ThemeCatalog.resolveHomeDesign("amber", "auto"))
        assertEquals(HomeDesign.MATRIX_TAGS, ThemeCatalog.resolveHomeDesign("ice", "auto"))
        assertEquals(HomeDesign.TYPEWRITER, ThemeCatalog.resolveHomeDesign("paper", "auto"))
        assertEquals(HomeDesign.CASSETTE, ThemeCatalog.resolveHomeDesign("sepia", "auto"))
        assertEquals(HomeDesign.POCKET_WATCH, ThemeCatalog.resolveHomeDesign("pocket", "auto"))
        assertEquals(HomeDesign.GAZETTE, ThemeCatalog.resolveHomeDesign("classic", HomeDesign.GAZETTE.key))
        assertEquals(39, HomeDesign.entries.size)
        assertFalse(HomeDesign.TEXT_ONLY.showsIcons)
        assertFalse(HomeDesign.TELETEXT.showsIcons)
        assertFalse(HomeDesign.MATRIX_TAGS.showsIcons)
        assertFalse(HomeDesign.TYPEWRITER.showsIcons)
        assertFalse(HomeDesign.RAIL_LEFT.showsIcons)
        assertTrue(HomeDesign.DASHBOARD.showsIcons)
        assertTrue(HomeDesign.CASSETTE.showsIcons)
        assertTrue(HomeDesign.RETICLE.showsIcons)
        assertTrue(HomeDesign.ORBITAL.showsIcons)
        assertTrue(HomeDesign.BOTTOM_HUD.showsIcons)
        assertTrue(HomeDesign.CAPSULE_MOD.showsIcons)
        assertTrue(HomeDesign.NOTCH_DECK.showsIcons)
        assertEquals(HomeDesign.ORBITAL, ThemeCatalog.resolveHomeDesign("classic", HomeDesign.ORBITAL.key))
        assertTrue(HomeStyles.ALL.size >= 25)
        assertEquals(45, ThemeCatalog.ALL.size)
        assertEquals(45, ThemeCatalog.ALL.distinctBy { it.id }.size)
        assertEquals(43, HomeStyles.ALL.distinctBy { it.id }.size)
        assertEquals(8, ThemeCatalog.featuredThemes.distinctBy { it.homeDesign }.size)
        for (theme in ThemeCatalog.featuredThemes) {
            assertEquals(theme.pairedBackdropId, HomeStyles.find(theme.pairedBackdropId).id)
            assertEquals(theme.homeDesign, ThemeCatalog.resolveHomeDesign(theme.id, "auto"))
        }
        val onyx = ThemeCatalog.ALL.first { it.id == "onyx_spectrum" }
        assertEquals("spectrum", onyx.pairedBackdropId)
        assertEquals(HomeDesign.TEXT_ONLY, onyx.homeDesign)
        assertEquals(20, IconStyle.entries.size)
    }

    @Test
    fun statusFormat_networkLabelsAndWifiBars() {
        assertEquals("5G+", StatusFormat.networkTypeLabel(13, 5))
        assertEquals("5G", StatusFormat.networkTypeLabel(20, 0))
        assertEquals("4G+", StatusFormat.networkTypeLabel(13, 1))
        assertEquals("4G", StatusFormat.networkTypeLabel(13, 0))
        assertEquals("E", StatusFormat.networkTypeLabel(2, 0))
        assertEquals(4, StatusFormat.wifiBarsFromRssi(-50))
        assertEquals(3, StatusFormat.wifiBarsFromRssi(-62))
        assertEquals(2, StatusFormat.wifiBarsFromRssi(-75))
        assertEquals(1, StatusFormat.wifiBarsFromRssi(-85))
        assertEquals(0, StatusFormat.wifiBarsFromRssi(-127))
    }

    @Test
    fun insightsMath_durationsDeltasAndHourlyBuckets() {
        assertEquals("1h 19m", InsightsMath.formatDuration(79L))
        assertEquals("47m", InsightsMath.formatDuration(47L))
        assertEquals("0m", InsightsMath.formatDuration(0L))
        assertEquals("2m 15s", InsightsMath.formatMinutesSeconds(135_000L))
        assertEquals("45s", InsightsMath.formatMinutesSeconds(45_000L))

        val (signUp, msgUp) = InsightsMath.formatDeltaDuration(79L * 60_000L, 62L * 60_000L, "usual by now")
        assertEquals(1, signUp)
        assertEquals("17m more than usual by now", msgUp)

        val (signDn, msgDn) = InsightsMath.formatDeltaCount(24, 35, "usual by now")
        assertEquals(-1, signDn)
        assertEquals("11 less than usual by now", msgDn)

        val buckets = LongArray(24)
        val dayStart = 1_000_000_000L
        InsightsMath.addMsAcrossHourlyBuckets(
            dayStart + 3_000_000L,
            dayStart + 4_200_000L,
            dayStart,
            buckets,
        )
        assertEquals(600_000L, buckets[0])
        assertEquals(600_000L, buckets[1])

        assertEquals("7h 15m", HealthData.formatSleepMinutes(435L))
        assertEquals("420 kcal", HealthData.formatKcal(420L))
    }

    @Test
    fun widgetsAndFolders_codecAndCategories() {
        val list = listOf(
            WidgetPlacement("w1", "clock_digital", WidgetSize.COMPACT, 0),
            WidgetPlacement("w2", "battery", WidgetSize.LARGE, 1, 0.25f, 0.75f, bgMode = 2, borderMode = 1, visibilityMode = 0, design = 2),
        )
        val encoded = WidgetCodec.encode(list)
        val decoded = WidgetCodec.decode(encoded)
        assertEquals(list, decoded)

        assertEquals("CLEAR", WeatherCondition.labelForWmo(0))
        assertEquals("CLOUDY", WeatherCondition.labelForWmo(2))
        assertEquals("RAIN", WeatherCondition.labelForWmo(61))
        assertEquals("STORM", WeatherCondition.labelForWmo(95))

        // Legacy 4-field codec string still decodes cleanly with -1f auto coordinates
        val legacy = WidgetCodec.decode("w0|alarm|compact|0")
        assertEquals(1, legacy.size)
        assertEquals(-1f, legacy[0].normX, 0.001f)
        assertEquals(-1f, legacy[0].normY, 0.001f)

        // Empty-space solver keeps widgets below TOP apps and above BOTTOM apps, rejecting overflow
        val (eTop1, eBot1) = HomeLayoutMath.emptyZone(zoneTop = 100f, zoneBot = 600f, appsHeight = 200f, alignBottom = false, gap = 10f)
        assertEquals(310f, eTop1, 0.01f)
        assertEquals(600f, eBot1, 0.01f)

        val (eTop2, eBot2) = HomeLayoutMath.emptyZone(zoneTop = 100f, zoneBot = 600f, appsHeight = 200f, alignBottom = true, gap = 10f)
        assertEquals(100f, eTop2, 0.01f)
        assertEquals(390f, eBot2, 0.01f)

        // Bottom HUD solver docks telemetry at bottom and places TOP/BOTTOM apps cleanly above it
        val hudTopMode = HomeLayoutMath.bottomHudLayout(upperTop = 100f, zoneBot = 700f, hudHeight = 110f, appsHeight = 160f, alignBottom = false, gap = 10f)
        assertEquals(100f, hudTopMode[0], 0.01f) // appsTop
        assertEquals(270f, hudTopMode[1], 0.01f) // emptyTop
        assertEquals(580f, hudTopMode[2], 0.01f) // emptyBot
        assertEquals(590f, hudTopMode[3], 0.01f) // hudTop

        val hudBotMode = HomeLayoutMath.bottomHudLayout(upperTop = 100f, zoneBot = 700f, hudHeight = 110f, appsHeight = 160f, alignBottom = true, gap = 10f)
        assertEquals(420f, hudBotMode[0], 0.01f) // appsTop docked just above HUD gap
        assertEquals(100f, hudBotMode[1], 0.01f) // emptyTop open at very top
        assertEquals(410f, hudBotMode[2], 0.01f) // emptyBot
        assertEquals(590f, hudBotMode[3], 0.01f) // hudTop

        val placed = HomeLayoutMath.resolvePlacements(
            widgets = listOf(
                WidgetPlacement("a", "clock_digital", WidgetSize.COMPACT, 0),
                WidgetPlacement("b", "weather", WidgetSize.COMPACT, 0),
                WidgetPlacement("c", "note", WidgetSize.LARGE, 0), // 140 tall won't fit after 90 + gap in 200px tall zone
            ),
            leftBound = 0f,
            contentW = 300f,
            emptyTop = 100f,
            emptyBot = 300f,
            gap = 10f,
        ) { sz ->
            when (sz) {
                WidgetSize.COMPACT -> 145f to 90f
                WidgetSize.WIDE -> 300f to 76f
                WidgetSize.LARGE -> 300f to 140f
            }
        }
        assertEquals(2, placed.size) // Compact a & b sit side-by-side inside empty space; c excluded because no empty room
        assertEquals(0f, placed[0].left, 0.1f)
        assertEquals(155f, placed[1].left, 0.1f)
        val pinned = WidgetPlacement("one", "weather", WidgetSize.COMPACT, 0, 0f, 0f)
        val recovered = HomeLayoutMath.resolvePlacements(
            listOf(pinned, pinned.copy(id = "two")), 0f, 300f, 100f, 200f, 10f
        ) { 145f to 90f }
        assertEquals(listOf(0f, 155f), recovered.map { it.left })

        assertEquals("Social", AppFolders.categorize("com.whatsapp", "WhatsApp", 0))
        assertEquals("Health", AppFolders.categorize("com.sec.android.app.shealth", "Samsung Health", 0))
        assertEquals("Finance", AppFolders.categorize("in.org.npci.upiapp", "BHIM", 0))
        assertEquals("Utilities", AppFolders.categorize("com.android.settings", "Settings", 0))

        // Tab drag reorder permutation: move tab 2 -> 0 out of [0, 1, 2]
        // Old 2 becomes 0; old 0 becomes 1; old 1 becomes 2
        val perm = TabReorderMath.permutationMap(2, 0, 3)
        assertEquals(1, perm[0])
        assertEquals(2, perm[1])
        assertEquals(0, perm[2])

        val themeIds = ThemeCatalog.ALL.map { it.id }.toSet()
        for (expectedId in listOf(
            "classic", "amber", "backlight", "ice", "paper", "terminal", "crash", "pocket", "color", "black",
            "phosphor", "indigo", "sepia", "cobalt", "crimson", "mint",
        )) {
            assertTrue(expectedId in themeIds)
        }
        val styleIds = HomeStyles.ALL.map { it.id }.toSet()
        for (expectedStyle in listOf(
            "plain", "grid", "skyline", "hills", "moon", "rays", "cassette", "floppy", "equaliser", "telly", "cubes", "globe",
            "radar", "circuit", "vinyl", "waves", "stars", "peaks", "matrix", "compass",
        )) {
            assertTrue(expectedStyle in styleIds)
        }
        assertEquals("plain", HomeStyles.find("unknown").id)
        assertEquals("rays", HomeStyles.find("rays").id)
    }

    @Test
    fun mediaSessionRules_retainsPausedAndStoppedWhileClearingNone() {
        // Playing & buffering
        assertTrue(MediaSessionRules.isPlayingState(android.media.session.PlaybackState.STATE_PLAYING))
        assertTrue(MediaSessionRules.isPlayingState(android.media.session.PlaybackState.STATE_BUFFERING))
        assertTrue(MediaSessionRules.shouldShowSession(android.media.session.PlaybackState.STATE_PLAYING, "Track"))

        // Paused or stopped in memory stays visible as paused (!isPlayingState)
        assertFalse(MediaSessionRules.isPlayingState(android.media.session.PlaybackState.STATE_PAUSED))
        assertFalse(MediaSessionRules.isPlayingState(android.media.session.PlaybackState.STATE_STOPPED))
        assertTrue(MediaSessionRules.shouldShowSession(android.media.session.PlaybackState.STATE_PAUSED, "Track"))
        assertTrue(MediaSessionRules.shouldShowSession(android.media.session.PlaybackState.STATE_STOPPED, "Track"))

        // Cleared metadata or STATE_NONE / STATE_ERROR hides the island unless seen active in memory
        assertFalse(MediaSessionRules.shouldShowSession(android.media.session.PlaybackState.STATE_PAUSED, ""))
        assertFalse(MediaSessionRules.shouldShowSession(android.media.session.PlaybackState.STATE_STOPPED, "  "))
        assertFalse(MediaSessionRules.shouldShowSession(android.media.session.PlaybackState.STATE_NONE, "Track"))
        assertTrue(MediaSessionRules.shouldShowSession(android.media.session.PlaybackState.STATE_NONE, "Track", wasActiveInMemory = true))
        assertFalse(MediaSessionRules.shouldShowSession(android.media.session.PlaybackState.STATE_ERROR, "Track"))
    }

    @Test
    fun homeTabFilter_excludesAssignedAppsAcrossActiveTabs() {
        val tabs = mapOf(
            0 to listOf("a/1", "b/2"),
            1 to listOf("c/3"),
            2 to listOf("d/4"), // Disabled if homePageCount == 2
        )
        // Multi-tab (2 tabs): tab 0 and tab 1 apps excluded regardless of which tab is edited
        val assignedTwoTabs = HomeTabFilter.assignedKeys(tabCount = 2, targetPage = 1) { tabs[it].orEmpty() }
        assertTrue("a/1" in assignedTwoTabs)
        assertTrue("b/2" in assignedTwoTabs)
        assertTrue("c/3" in assignedTwoTabs)
        assertFalse("d/4" in assignedTwoTabs)

        // Multi-tab (3 tabs): all 3 tabs excluded
        val assignedThreeTabs = HomeTabFilter.assignedKeys(tabCount = 3, targetPage = 0) { tabs[it].orEmpty() }
        assertEquals(setOf("a/1", "b/2", "c/3", "d/4"), assignedThreeTabs)

        // Single tab: only tab 0 excluded
        val singleTab = HomeTabFilter.assignedKeys(tabCount = 1, targetPage = 0) { tabs[it].orEmpty() }
        assertEquals(setOf("a/1", "b/2"), singleTab)
    }

    @Test
    fun drawerIndexMath_mapsSymbolsAndLettersToTargetRows() {
        val labels = listOf("1Password", "Alpha", "Beta", "Delta", "Zeta")
        assertEquals(0, DrawerIndexMath.targetRowForLetter('#', labels))
        assertEquals(1, DrawerIndexMath.targetRowForLetter('A', labels))
        assertEquals(2, DrawerIndexMath.targetRowForLetter('B', labels))
        assertEquals(3, DrawerIndexMath.targetRowForLetter('C', labels)) // skips missing C -> Delta
        assertEquals(4, DrawerIndexMath.targetRowForLetter('Z', labels))
        assertEquals(0, DrawerIndexMath.targetRowForLetter('A', emptyList()))

        assertEquals(1f, DrawerIndexMath.raisedCosineBulge(0f, 4.6f), 0.001f)
        assertTrue(DrawerIndexMath.raisedCosineBulge(1.5f, 4.6f) > DrawerIndexMath.raisedCosineBulge(3.0f, 4.6f))
        assertEquals(0f, DrawerIndexMath.raisedCosineBulge(4.6f, 4.6f), 0.001f)
    }

    @Test
    fun fileSearchFormat_tagsSizesAndFolders() {
        assertEquals("PDF", FileSearchFormat.extTagFor("notes.pdf", "application/pdf"))
        assertEquals("IMG", FileSearchFormat.extTagFor("photo.jpg", "image/jpeg"))
        assertEquals("APK", FileSearchFormat.extTagFor("build.apk", "application/vnd.android.package-archive"))
        assertEquals("512 B", FileSearchFormat.formatSize(512L))
        assertEquals("14 KB", FileSearchFormat.formatSize(14L * 1024L))
        assertEquals("2.5 MB", FileSearchFormat.formatSize((2.5 * 1024.0 * 1024.0).toLong()))
        assertEquals("Download", FileSearchFormat.folderLabel("Download/"))
        assertEquals("Docs", FileSearchFormat.folderLabel("Documents/Work/Docs/"))
    }

    @Test
    fun weatherFormat_batteryTempAndUnits() {
        assertEquals(34.5f, WeatherFormat.batteryTempFromTenths(345), 0.01f)
        assertTrue(WeatherFormat.batteryTempFromTenths(Int.MIN_VALUE).isNaN())
        assertEquals("35°C", WeatherFormat.formatTemp(34.6f, TempUnit.C))
        assertEquals("94°F", WeatherFormat.formatTemp(34.6f, TempUnit.F))
        assertEquals("35°C / 94°F", WeatherFormat.formatTemp(34.6f, TempUnit.BOTH))
        assertEquals("35°C", WeatherFormat.formatShortTemp(34.6f, TempUnit.BOTH))
    }

    @Test
    fun insightsMath_bytesPowerAndWeightedShares() {
        assertEquals("512 B", InsightsMath.formatBytes(512L))
        assertEquals("14 KB", InsightsMath.formatBytes(14L * 1024L))
        assertEquals("2.5 MB", InsightsMath.formatBytes((2.5 * 1024.0 * 1024.0).toLong()))
        assertEquals("1.50 GB", InsightsMath.formatBytes((1.5 * 1024.0 * 1024.0 * 1024.0).toLong()))

        assertEquals(-420, InsightsMath.normalizeCurrentMa(-420_000))
        assertEquals(1850, InsightsMath.normalizeCurrentMa(1850))
        assertEquals(Int.MIN_VALUE, InsightsMath.normalizeCurrentMa(0))

        assertEquals("-1.7W", InsightsMath.formatPowerWatts(-420, 4050, charging = false))
        assertEquals("+7.5W", InsightsMath.formatPowerWatts(1850, 4050, charging = true))
        assertEquals("+25 mA", InsightsMath.formatPowerWatts(25, 4310, charging = true, fullCharged = false))
        assertEquals("FULL", InsightsMath.formatPowerWatts(12, 4310, charging = true, fullCharged = true))

        val shares = InsightsMath.computeWeightedShares(listOf("game" to 60f, "chat" to 40f))
        assertEquals(60, shares["game"])
        assertEquals(40, shares["chat"])

        assertEquals("Games", InsightsMath.categoryLabel(android.content.pm.ApplicationInfo.CATEGORY_GAME, "com.x.game", "Game"))
        assertEquals("Video", InsightsMath.categoryLabel(android.content.pm.ApplicationInfo.CATEGORY_VIDEO, "com.google.android.youtube", "YouTube"))
    }

    @Test
    fun batteryHistoryMath_deltasCapacityAndAverages() {
        val d1 = BatteryHistoryMath.computeDelta(prevLevel = 80, currLevel = 76, isCharging = false, isInteractive = true)
        assertEquals(4, d1.drainedDelta)
        assertEquals(4, d1.screenDrainedDelta)
        assertEquals(0, d1.chargedDelta)

        val d2 = BatteryHistoryMath.computeDelta(prevLevel = 76, currLevel = 73, isCharging = false, isInteractive = false)
        assertEquals(3, d2.drainedDelta)
        assertEquals(0, d2.screenDrainedDelta)

        // Large single discharge (> 60%) away from launcher is preserved intact
        val dBig = BatteryHistoryMath.computeDelta(prevLevel = 98, currLevel = 15, isCharging = false, isInteractive = true)
        assertEquals(83, dBig.drainedDelta)
        assertEquals(83, dBig.screenDrainedDelta)

        val c1 = BatteryHistoryMath.computeDelta(prevLevel = 50, currLevel = 68, isCharging = true, isInteractive = false)
        assertEquals(0, c1.drainedDelta)
        assertEquals(18, c1.chargedDelta)

        assertEquals(5000, BatteryHistoryMath.estimateFullCapacityMah(chargeCounterMah = 3000, levelPct = 60))
        assertEquals(93, BatteryHistoryMath.calculateHealthPct(usableFullMah = 3597, ratedCapacityMah = 3880))
        assertEquals("2024-06-15", BatteryHistoryMath.normalizeDateInput("15/06/2024", nowMs = 1_800_000_000_000L))
        val startMs = BatteryHistoryMath.parseDateMillis("2024-06-15")
        val endCal = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 7, 12, 0, 0) }
        assertEquals("2y 5mo", BatteryHistoryMath.formatAge(startMs, endCal.timeInMillis))
        assertEquals(6.0f, BatteryHistoryMath.estimateHoursRemaining(chargeCounterMah = 3000, currentMa = -500, charging = false), 0.01f)

        val (avg, cnt) = BatteryHistoryMath.averageObservedDrain(
            listOf("2026-12-05", "2026-12-06", "2026-12-07"),
            mapOf("2026-12-05" to "40", "2026-12-07" to "60"),
        )
        assertEquals(50, avg)
        assertEquals(2, cnt)

        // Heavy screen + mobile video beats lightweight passive pedometer service
        val instaScore = InsightsMath.appPowerScore(
            fgMs = 30 * 60_000L,
            bgServiceMs = 0L,
            pmCategory = android.content.pm.ApplicationInfo.CATEGORY_SOCIAL,
            mobileBytes = 120L * 1024L * 1024L,
            wifiBytes = 0L,
            launches = 10,
        )
        val pedometerScore = InsightsMath.appPowerScore(
            fgMs = 0L,
            bgServiceMs = 330 * 60_000L,
            pmCategory = android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED,
            mobileBytes = 0L,
            wifiBytes = 0L,
            launches = 0,
        )
        assertTrue(instaScore > pedometerScore)
    }

    @Test
    fun homeLayoutMath_topBottomAndSplitDeckPlacements() {
        assertEquals(100f, HomeLayoutMath.appsTop(100f, 600f, 180f, alignBottom = false), 0.01f)
        assertEquals(420f, HomeLayoutMath.appsTop(100f, 600f, 180f, alignBottom = true), 0.01f)
        // Overflowing app list clamps cleanly to top so items remain scrollable
        assertEquals(100f, HomeLayoutMath.appsTop(100f, 600f, 650f, alignBottom = true), 0.01f)

        val splitTop = HomeLayoutMath.splitDeckLayout(100f, 600f, metricsHeight = 160f, appsHeight = 200f, alignBottom = false, gap = 10f)
        assertEquals(100f, splitTop[0], 0.01f)
        assertEquals(100f, splitTop[1], 0.01f)
        assertEquals(310f, splitTop[2], 0.01f)
        assertEquals(600f, splitTop[3], 0.01f)

        val splitBot = HomeLayoutMath.splitDeckLayout(100f, 600f, metricsHeight = 160f, appsHeight = 200f, alignBottom = true, gap = 10f)
        assertEquals(400f, splitBot[0], 0.01f)
        assertEquals(400f, splitBot[1], 0.01f)
        assertEquals(100f, splitBot[2], 0.01f)
        assertEquals(390f, splitBot[3], 0.01f)
    }

    @Test
    fun drawGestureRecognizer_matchesPWCIAndGuardsSwipes() {
        fun pts(vararg xy: Float): List<DrawGestureRecognizer.StrokePt> {
            val out = ArrayList<DrawGestureRecognizer.StrokePt>(xy.size / 2)
            var i = 0
            while (i + 1 < xy.size) {
                out.add(DrawGestureRecognizer.StrokePt(xy[i], xy[i + 1]))
                i += 2
            }
            return out
        }

        val active = setOf("P", "W", "C", "I")

        // 1-stroke P (down stem + retrace up + upper loop)
        val p1 = pts(200f, 300f, 200f, 600f, 200f, 300f, 340f, 310f, 370f, 370f, 320f, 430f, 200f, 435f)
        assertEquals("P", DrawGestureRecognizer.recognize(listOf(p1), active)?.letter)

        // 2-stroke P (stem down + separate top loop)
        val pStem = pts(200f, 300f, 200f, 600f)
        assertTrue(DrawGestureRecognizer.mightBeStemPrefix(pStem))
        val pLoop = pts(200f, 300f, 350f, 320f, 360f, 400f, 200f, 435f)
        assertEquals("P", DrawGestureRecognizer.recognize(listOf(pStem, pLoop), active)?.letter)

        // W gesture
        val wStroke = pts(100f, 300f, 170f, 560f, 250f, 380f, 330f, 560f, 400f, 300f)
        assertEquals("W", DrawGestureRecognizer.recognize(listOf(wStroke), active)?.letter)

        // C gesture
        val cStroke = pts(360f, 320f, 260f, 280f, 160f, 350f, 140f, 450f, 170f, 560f, 270f, 600f, 360f, 565f)
        assertEquals("C", DrawGestureRecognizer.recognize(listOf(cStroke), active)?.letter)

        // I downward vertical stem
        val iStroke = pts(300f, 300f, 302f, 440f, 299f, 580f)
        assertEquals("I", DrawGestureRecognizer.recognize(listOf(iStroke), active)?.letter)

        // Upward straight Drawer swipe detection & horizontal page swipe detection
        val upSwipe = pts(300f, 650f, 305f, 520f, 302f, 380f)
        assertTrue(DrawGestureRecognizer.isUpwardDrawerSwipe(upSwipe, minRisePx = 100f))
        assertFalse(DrawGestureRecognizer.isUpwardDrawerSwipe(iStroke, minRisePx = 100f))

        val leftSwipe = pts(600f, 500f, 400f, 505f, 200f, 498f)
        assertEquals(1, DrawGestureRecognizer.isHorizontalPageSwipe(leftSwipe, minSpanPx = 120f))

        // Straight & bowed diagonal slashes (with entry hook) or horizontal dashes must NOT falsely match 'W'
        val slash = pts(180f, 460f, 280f, 395f, 380f, 330f, 480f, 265f)
        assertEquals(null, DrawGestureRecognizer.recognize(listOf(slash), active))
        val bowedHookSlash = pts(175f, 468f, 195f, 465f, 260f, 415f, 360f, 345f, 480f, 260f)
        assertEquals(null, DrawGestureRecognizer.recognize(listOf(bowedHookSlash), active))
        val dash = pts(180f, 400f, 320f, 402f, 460f, 399f)
        assertEquals(null, DrawGestureRecognizer.recognize(listOf(dash), active))

        // Encode/Decode custom gesture round-trip
        val encoded = DrawGestureRecognizer.encodeStrokes(listOf(wStroke))
        val customMatch = DrawGestureRecognizer.recognize(listOf(wStroke), active, mapOf("X" to encoded))
        assertEquals("X", customMatch?.letter)

        // Extended dotted lowercase 'i' (stem + dot tap) and 3-stroke serif 'I'
        val iStem = pts(300f, 340f, 300f, 560f)
        val iDot = pts(300f, 290f, 302f, 292f)
        assertEquals("I", DrawGestureRecognizer.recognize(listOf(iStem, iDot), active)?.letter)

        val serifTop = pts(220f, 300f, 380f, 300f)
        val serifMid = pts(300f, 300f, 300f, 560f)
        val serifBot = pts(220f, 560f, 380f, 560f)
        assertTrue(DrawGestureRecognizer.shouldWaitForExtendedStroke(listOf(serifTop), active, emptyMap()))
        assertTrue(DrawGestureRecognizer.shouldWaitForExtendedStroke(listOf(serifTop, serifMid), active, emptyMap()))
        assertEquals("I", DrawGestureRecognizer.recognize(listOf(serifTop, serifMid, serifBot), active)?.letter)

        // Multi-instance custom variations per key (both instance 1 and instance 2 recognize cleanly)
        val zig = pts(100f, 300f, 300f, 300f, 150f, 500f, 350f, 500f)
        val triangle = pts(250f, 250f, 150f, 450f, 350f, 450f, 250f, 250f)
        var multi = DrawGestureRecognizer.appendCustomInstance(null, DrawGestureRecognizer.encodeStrokes(listOf(zig)))
        multi = DrawGestureRecognizer.appendCustomInstance(multi, DrawGestureRecognizer.encodeStrokes(listOf(triangle)))
        assertEquals(2, DrawGestureRecognizer.decodeInstanceList(multi).size)
        val customMap = mapOf("BOLT" to multi)
        assertEquals("BOLT", DrawGestureRecognizer.recognize(listOf(zig), active + "BOLT", customMap)?.letter)
        assertEquals("BOLT", DrawGestureRecognizer.recognize(listOf(triangle), active + "BOLT", customMap)?.letter)

        // Custom Actions catalog and Speed Dial / URL codecs
        assertTrue(DrawActionCatalog.PRESETS.size >= 8)
        assertEquals("Dial +919876543210", DrawActionCatalog.displayLabel(DrawActionCatalog.makeSpeedDial("+91 987-654-3210")))
        assertEquals("Web: retro.dev", DrawActionCatalog.displayLabel(DrawActionCatalog.makeUrl("retro.dev/app")))
        assertEquals("Toggle Flashlight", DrawActionCatalog.displayLabel(DrawActionCatalog.FLASHLIGHT))
    }
}

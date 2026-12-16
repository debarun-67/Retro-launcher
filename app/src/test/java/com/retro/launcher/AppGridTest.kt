package com.retro.launcher

import com.retro.launcher.core.AppGrid
import com.retro.launcher.core.HomeDesign
import org.junit.Assert.assertTrue
import org.junit.Test

class AppGridTest {
    @Test fun fullThemesUseDistinctLayoutsWithoutTheMetricStrip() {
        val designs = com.retro.launcher.core.ThemeCatalog.signatureThemes.map { it.homeDesign }
        assertTrue(designs.toSet() == setOf(HomeDesign.DIAL, HomeDesign.POSTER, HomeDesign.ALMANAC))
        assertTrue(designs.all { it.usesSignatureHeader })
        assertTrue(!HomeDesign.ORGANIZER.usesSignatureHeader)
    }

    @Test fun touchTargetsStayInsideMeasuredBlockAndDoNotOverlap() {
        val layouts = HomeDesign.entries.filter { it.usesSignatureHeader }
        for (layout in layouts) for (count in 1..64) {
            val height = AppGrid.height(layout, count)
            val cells = List(count) { AppGrid.slot(layout, it, count) }
            for ((index, cell) in cells.withIndex()) {
                assertTrue(cell.left >= 0 && cell.left + cell.width <= 1.00001f)
                assertTrue(cell.top >= 0 && cell.top + cell.height <= height)
                assertTrue(cell.width > 0 && cell.height >= 48)
                for (j in 0 until index) {
                    val other = cells[j]
                    assertTrue("$layout $count $index $j", cell.left + cell.width <= other.left + 0.00001f ||
                        other.left + other.width <= cell.left + 0.00001f ||
                        cell.top + cell.height <= other.top || other.top + other.height <= cell.top)
                }
            }
        }
    }
}

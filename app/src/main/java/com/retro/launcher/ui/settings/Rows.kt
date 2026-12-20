package com.retro.launcher.ui.settings

import com.retro.launcher.core.HomeDesign
import com.retro.launcher.core.IconStyle
import com.retro.launcher.core.ThemeSpec

/**
 * Data-driven settings row registry model.
 * Adding a setting is one entry in a SettingSection.
 */
data class SettingSection(
    val title: String?,
    val rows: List<SettingRow>,
)

sealed class SettingRow {
    abstract val label: String
    abstract val helperText: String?

    data class Nav(
        override val label: String,
        val value: () -> String,
        override val helperText: String? = null,
        val showChevron: Boolean = true,
        val themeSwatch: ThemeSpec? = null,
        val stylePreviewId: String? = null,
        val homeDesignPreview: HomeDesign? = null,
        val iconStylePreview: IconStyle? = null,
        val clockPreview: com.retro.launcher.core.WidgetPlacement? = null,
        val quickAdd: (() -> Unit)? = null,
        val alreadyAdded: Boolean = false,
        val onClick: () -> Unit,
    ) : SettingRow()

    data class Segmented(
        override val label: String,
        val options: List<String>,
        val selectedIndex: () -> Int,
        override val helperText: String? = null,
        val onSelect: (Int) -> Unit,
    ) : SettingRow()

    data class Stepper(
        override val label: String,
        val min: Int = 0,
        val max: Int = 10,
        val value: () -> Int,
        override val helperText: String? = null,
        val onChange: (Int) -> Unit,
    ) : SettingRow()

    data class Toggle(
        override val label: String,
        val onLabel: String = "ON",
        val offLabel: String = "OFF",
        val checked: () -> Boolean,
        override val helperText: String? = null,
        val onToggle: (Boolean) -> Unit,
    ) : SettingRow()
}

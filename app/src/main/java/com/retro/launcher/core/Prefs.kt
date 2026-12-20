package com.retro.launcher.core

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

enum class ColorsMode(val key: String) {
    LIGHT("light"),
    DARK("dark"),
    FOLLOW_SUN("follow_sun");

    companion object {
        fun fromKey(k: String?): ColorsMode = entries.firstOrNull { it.key == k } ?: DARK
    }
}

enum class TempUnit(val key: String, val label: String) {
    BOTH("both", "BOTH"),
    C("c", "°C"),
    F("f", "°F");

    companion object {
        fun fromKey(k: String?): TempUnit = entries.firstOrNull { it.key == k } ?: BOTH
    }
}

enum class WidgetSize(val key: String, val label: String) {
    COMPACT("compact", "SMALL"),
    WIDE("wide", "WIDE"),
    LARGE("large", "LARGE");

    companion object {
        fun fromKey(k: String?): WidgetSize = entries.firstOrNull { it.key == k } ?: WIDE
    }
}

enum class FolderLogoStyle(val key: String, val label: String) {
    FADED_MONO("faded_mono", "FADED LOGO"),
    PIXEL("pixel", "PIXEL"),
    TEXT("text", "NAMES");

    companion object {
        fun fromKey(k: String?): FolderLogoStyle = entries.firstOrNull { it.key == k } ?: FADED_MONO
    }
}

enum class IconStyle(val key: String, val label: String, val note: String) {
    PIXEL("pixel", "Pixel", "Classic crisp 1-bit pixel art"),
    FILM("film", "Film edges", "Inspired by Matinee"),
    PORT("port", "Porthole", "Inspired by Regatta"),
    DISC("disc", "Record label", "Inspired by Blue Note"),
    FOLD("fold", "Folded corner", "Inspired by Persimmon"),
    GEM("gem", "Faceted gem", "Inspired by Ultraviolet"),
    UNDERLINE("underline", "Brush underline", "Inspired by Mulberry"),
    LEAF("leaf", "Leaf outline", "Inspired by Matcha"),
    HALO("halo", "Broken halo", "Inspired by Eclipse"),
    SHIELD("shield", "Trail badge", "Inspired by Base Camp"),
    RAILS("rails", "Twin rails", "Inspired by Laser Club"),
    FRAMED("framed", "Keycap", "Tactile bordered keycap shadow frame"),
    INVERTED("inverted", "Invert", "Solid high-contrast LCD badge cutout"),
    DITHER("dither", "Dither", "Dot-matrix patterned tile backdrop"),
    VECTOR("vector", "Outline", "Smooth rounded outline badge"),
    CIRCLE_BADGE("stamp", "Stamp", "Circular watch-dial coin ring badge"),
    CRT_SCAN("crt_scan", "Scanline", "Raster scanline tile with crisp bezel"),
    CHISEL("chisel", "Bevel 3D", "Sculpted classic raised desktop key"),
    DOT_MATRIX("dot_matrix", "LED Grid", "Segmented LCD dot-matrix pixel cells"),
    CROSSHAIR("target", "Target", "Open HUD viewfinder corner brackets");

    companion object {
        fun fromKey(k: String?): IconStyle = entries.firstOrNull { it.key == k } ?: PIXEL
    }
}

enum class HomeDesign(
    val key: String,
    val label: String,
    val note: String,
    val showsIcons: Boolean = true,
) {
    CINEMA("cinema", "Film Strip", "Flip clock and cinema frames"),
    SAIL("sail", "Ocean Swell", "Apps rise and fall in gentle waves"),
    GROOVE("groove", "Track List", "Turntable clock and paired tracks"),
    PAPERFOLD("paperfold", "Folded Paper", "Stacked time and folded corners"),
    PRISM("prism", "Kaleidoscope", "Interlocking rows of diamonds"),
    VERSE("verse", "Verse", "Time in words and a quiet type index", false),
    GARDEN("garden", "Greenhouse", "Arched windows and growing vines"),
    LUNAR("lunar", "Moonrise", "A crescent and curved app rows"),
    TRAIL("trail", "Switchbacks", "Mountain clock and zigzag shortcuts"),
    PULSE("pulse", "Sequencer", "Digital time and a compact pad bank"),
    POSTER("poster", "Poster", "Oversized clock and bold app names", false),
    DIAL("dial", "Dial", "Eight shortcuts around a live clock"),
    ALMANAC("almanac", "Almanac", "Month calendar and serif directory"),
    MOSAIC("mosaic", "Mosaic", "Alternating large and small tiles"),
    HONEYCOMB("honeycomb", "Honeycomb", "Staggered rows of hexagonal icons"),
    HEADLINERS("headliners", "Headliners", "Three favourites above a compact grid"),
    TICKETS("tickets", "Ticket Roll", "Two columns of perforated stubs"),
    FILES("files", "File Index", "Text-only tabs in three columns", false),
    TIMELINE("timeline", "Timeline", "App pairs along a central track"),
    ORGANIZER("organizer", "Organizer", "Solid date chip & classic 4-col LCD icon grid", true),
    TEXT_ONLY("text_only", "Plain List", "No icons — pure app titles & clean hairline metrics", false),
    TERMINAL("terminal", "Terminal", "Command prompt header & 2-col CLI directory", true),
    HANDHELD("handheld", "Handheld", "Drop-shadow LCD tiles & 3-col cartridge cards", true),
    SPLIT_DECK("split_deck", "Split Deck", "Left vertical metrics stack & right 2-col app deck", true),
    TELETEXT("teletext", "Teletext", "No icons — numbered broadcast channel index & ticker", false),
    BLUEPRINT("blueprint", "Blueprint", "CAD crosshairs & 3-col coordinate schematic", true),
    CRT_BEZEL("crt", "CRT Bezel", "Scanlines & phosphor monitor bezel framing", true),
    GAZETTE("gazette", "Gazette", "Editorial masthead, open rules & 2-col directory", true),
    MATRIX_TAGS("tag_cloud", "Tag Cloud", "No icons — compact wrapping retro shortcut pills", false),
    POCKET_WATCH("compact_strip", "Compact", "Centered capsule header & tight 5-col icon dock", true),
    TYPEWRITER("index_card", "Index Card", "No icons — ruled card lines with [F1] shortcut tabs", false),
    DASHBOARD("dashboard", "Dashboard", "Hero metric split box & 4-col calculator keypad", true),
    CASSETTE("cassette", "Cassette", "Dual-spool tape chassis & 2-col stereo cards", true),
    RETICLE("reticle", "Reticle Grid", "Dotted crosshairs, corner-bracket bar & 3-col target grid", true),
    ORBITAL("orbital", "Orbital Rings", "Centered pill bar, circular dial gauges & round medallions", true),
    BOTTOM_HUD("bottom_hud", "Flipped Dock", "Clean top open deck & bottom-docked telemetry HUD", true),
    RAIL_LEFT("side_spine", "Side Spine", "No icons — left vertical node spine & numbered index", false),
    CAPSULE_MOD("capsule", "Capsule Pills", "Split capsule top bar, circle + pill telemetry & 4-col bubbles", true),
    NOTCH_DECK("chamfer", "Chamfer Deck", "45° beveled avionics wing header & chamfered pods", true);

    val isStudio: Boolean
        get() = when (this) {
            CINEMA, SAIL, GROOVE, PAPERFOLD, PRISM, VERSE, GARDEN, LUNAR, TRAIL, PULSE -> true
            else -> false
        }

    val usesSignatureHeader: Boolean
        get() = when (this) {
            POSTER, DIAL, ALMANAC, MOSAIC, HONEYCOMB, HEADLINERS, TICKETS, FILES, TIMELINE -> true
            else -> isStudio
        }

    /** Header, metric strip and search treatment used alongside the app grid. */
    val chrome: HomeDesign
        get() = when (this) {
            CINEMA -> CASSETTE
            SAIL -> ORBITAL
            GROOVE -> TYPEWRITER
            PAPERFOLD -> NOTCH_DECK
            PRISM -> BLUEPRINT
            VERSE -> TEXT_ONLY
            GARDEN -> CAPSULE_MOD
            LUNAR -> ORBITAL
            TRAIL -> RETICLE
            PULSE -> TERMINAL
            POSTER -> TEXT_ONLY
            DIAL -> ORBITAL
            ALMANAC -> GAZETTE
            MOSAIC -> HANDHELD
            HONEYCOMB -> ORBITAL
            HEADLINERS -> CAPSULE_MOD
            TICKETS -> NOTCH_DECK
            FILES -> TYPEWRITER
            TIMELINE -> RETICLE
            else -> this
        }

    companion object {
        fun fromKey(k: String?): HomeDesign? = entries.firstOrNull { it.key == k }
    }
}

object TabReorderMath {
    /** Returns mapping: oldIndex -> newIndex after removing item at fromIdx and inserting at toIdx. */
    fun permutationMap(fromIdx: Int, toIdx: Int, count: Int): IntArray {
        val perm = IntArray(count) { it }
        if (count <= 1 || fromIdx !in 0 until count || toIdx !in 0 until count || fromIdx == toIdx) {
            return perm
        }
        val order = (0 until count).toMutableList()
        val moved = order.removeAt(fromIdx)
        order.add(toIdx, moved)
        for (newIdx in order.indices) {
            perm[order[newIdx]] = newIdx
        }
        return perm
    }
}

data class WidgetPlacement(
    val id: String,
    val type: String,
    val size: WidgetSize,
    val page: Int,
    val normX: Float = -1f,
    val normY: Float = -1f,
    val bgMode: Int = 0,          // 0 = SOLID, 1 = SOFT, 2 = CLEAR
    val borderMode: Int = 0,      // 0 = CRISP, 1 = SHADOW, 2 = NONE
    val visibilityMode: Int = 1,  // 0 = SUBTLE, 1 = NORMAL, 2 = BOLD
    val design: Int = 0,
)

object WidgetCodec {
    fun decode(raw: String?): List<WidgetPlacement> {
        if (raw.isNullOrEmpty()) return emptyList()
        val out = ArrayList<WidgetPlacement>()
        for (line in raw.split('\n')) {
            if (line.isEmpty()) continue
            val parts = line.split('|')
            if (parts.size < 4) continue
            val id = parts[0].ifEmpty { continue }
            val type = parts[1].ifEmpty { continue }
            val size = WidgetSize.fromKey(parts[2])
            val page = (parts[3].toIntOrNull() ?: 0).coerceIn(0, 4)
            val nx = parts.getOrNull(4)?.toFloatOrNull()?.let { if (it in 0f..1f) it else -1f } ?: -1f
            val ny = parts.getOrNull(5)?.toFloatOrNull()?.let { if (it in 0f..1f) it else -1f } ?: -1f
            val bg = (parts.getOrNull(6)?.toIntOrNull() ?: 0).coerceIn(0, 2)
            val bd = (parts.getOrNull(7)?.toIntOrNull() ?: 0).coerceIn(0, 2)
            val vis = (parts.getOrNull(8)?.toIntOrNull() ?: 1).coerceIn(0, 2)
            out.add(WidgetPlacement(id, type, size, page, nx, ny, bg, bd, vis, parts.getOrNull(9)?.toIntOrNull()?.coerceIn(0, 2) ?: 0))
        }
        return out
    }

    fun encode(list: List<WidgetPlacement>): String =
        list.joinToString("\n") { w ->
            val p = w.page.coerceIn(0, 4)
            val bg = w.bgMode.coerceIn(0, 2)
            val bd = w.borderMode.coerceIn(0, 2)
            val vis = w.visibilityMode.coerceIn(0, 2)
            val hasCoords = w.normX in 0f..1f && w.normY in 0f..1f
            val hasCustomStyle = w.design != 0 || bg != 0 || bd != 0 || vis != 1
            when {
                hasCustomStyle -> {
                    val nx = if (w.normX in 0f..1f) w.normX else -1f
                    val ny = if (w.normY in 0f..1f) w.normY else -1f
                    "${w.id}|${w.type}|${w.size.key}|$p|$nx|$ny|$bg|$bd|$vis" + if (w.design == 0) "" else "|${w.design}"
                }
                hasCoords -> "${w.id}|${w.type}|${w.size.key}|$p|${w.normX}|${w.normY}"
                else -> "${w.id}|${w.type}|${w.size.key}|$p"
            }
        }
}

/**
 * Typed wrapper around a single SharedPreferences file ("retro_launcher").
 * All mutations use apply().
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("retro_launcher", Context.MODE_PRIVATE)

    private val previousLook = context.applicationContext.getSharedPreferences("previous_look", Context.MODE_PRIVATE)
    private val lookKeys = setOf("theme", "home_style", "home_style_strength", "home_design",
        "icon_style", "home_apps_bottom", "colors", "tint", "contrast", "palette_1", "palette_2", "palette_3")

    private fun copyLook(values: Map<String, *>, destination: SharedPreferences) {
        val edit = destination.edit()
        for (key in lookKeys) when (val value = values[key]) {
            is String -> edit.putString(key, value)
            is Int -> edit.putInt(key, value)
            is Boolean -> edit.putBoolean(key, value)
            null -> edit.remove(key)
        }
        if (destination === previousLook) edit.putBoolean("saved", true)
        edit.apply()
    }

    fun rememberLook() = copyLook(sp.all, previousLook)

    fun restoreLook() {
        val saved = previousLook.all
        if (saved["saved"] != true) return
        rememberLook()
        copyLook(saved, sp)
    }

    val hasPreviousLook get() = previousLook.getBoolean("saved", false)

    var setupSeen: Boolean
        get() = sp.getBoolean("setup_seen", false)
        set(value) = sp.edit().putBoolean("setup_seen", value).apply()

    var motion: Boolean
        get() = sp.getBoolean("motion_v2", true)
        set(value) = sp.edit().putBoolean("motion_v2", value).apply()

    var gestureSensitivity: DrawGestureRecognizer.Sensitivity
        get() {
            val fallback = if (sp.getBoolean("precise_gestures", false)) 2 else 1
            return DrawGestureRecognizer.Sensitivity.entries[sp.getInt("gesture_sensitivity", fallback).coerceIn(0, 2)]
        }
        set(value) = sp.edit().putInt("gesture_sensitivity", value.ordinal).remove("precise_gestures").apply()

    fun palette(slot: Int) = Palette.parse(sp.getString("palette_$slot", null))

    fun applyPalette(slot: Int, colors: Palette) {
        require(slot in 1..3 && colors.readable())
        rememberLook()
        val design = Theme.homeDesign.key
        sp.edit().putString("palette_$slot", colors.encode()).putString("theme", "palette_$slot")
            .putString("home_design", design).putString("colors", "dark")
            .putInt("tint", 0).putInt("contrast", 0).apply()
    }

    fun exportSetup(output: java.io.OutputStream, context: Context) {
        val snapshot = sp.all
        val photo = if (snapshot["home_style"] == "photo") PersonalWallpaper.bytes(context) else null
        LauncherBackup.write(output, snapshot, photo)
    }

    fun importSetup(values: Map<String, Any>) {
        previousLook.edit().clear().apply()
        val edit = sp.edit()
        LauncherBackup.keys.forEach { edit.remove(it) }
        for ((key, value) in values) {
            require(key in LauncherBackup.keys)
            when (value) {
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is String -> edit.putString(key, value)
                is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        check(edit.putBoolean("setup_seen", true).putBoolean("home_edit_mode", false).commit())
    }

    var themeId: String
        get() = sp.getString("theme", "classic") ?: "classic"
        set(v) = sp.edit().putString("theme", v).apply()

    var homeStyleId: String
        get() = sp.getString("home_style", "plain") ?: "plain"
        set(v) = sp.edit().putString("home_style", v).apply()

    var homeStyleStrength: Int
        get() = sp.getInt("home_style_strength", 1).coerceIn(0, 2)
        set(v) = sp.edit().putInt("home_style_strength", v.coerceIn(0, 2)).apply()

    var iconStyle: IconStyle
        get() = IconStyle.fromKey(sp.getString("icon_style", IconStyle.PIXEL.key))
        set(v) = sp.edit().putString("icon_style", v.key).apply()

    var homeDesignOverride: String
        get() = sp.getString("home_design", "auto") ?: "auto"
        set(v) = sp.edit().putString("home_design", v).apply()

    var colorsMode: ColorsMode
        get() = ColorsMode.fromKey(sp.getString("colors", ColorsMode.DARK.key))
        set(v) = sp.edit().putString("colors", v.key).apply()

    var tint: Int
        get() = sp.getInt("tint", 0).coerceIn(0, 10)
        set(v) = sp.edit().putInt("tint", v.coerceIn(0, 10)).apply()

    var contrast: Int
        get() = sp.getInt("contrast", 0).coerceIn(0, 10)
        set(v) = sp.edit().putInt("contrast", v.coerceIn(0, 10)).apply()

    var notificationBarShown: Boolean
        get() = sp.getBoolean("notification_bar", true)
        set(v) = sp.edit().putBoolean("notification_bar", v).apply()

    var essentialsInitialized: Boolean
        get() = sp.getBoolean("essentials_init", false)
        set(v) = sp.edit().putBoolean("essentials_init", v).apply()

    var essentials: List<String>
        get() {
            val raw = sp.getString("essentials", "") ?: ""
            if (raw.isEmpty()) return emptyList()
            return raw.split('\n').filter { it.isNotEmpty() }
        }
        set(list) = sp.edit().putString("essentials", list.joinToString("\n")).apply()

    var hiddenApps: Set<String>
        get() = sp.getStringSet("hidden_apps", emptySet())?.toSet() ?: emptySet()
        set(set) = sp.edit().putStringSet("hidden_apps", set.toSet()).apply()

    var renamedApps: Map<String, String>
        get() = readStringMap("renamed_apps")
        set(map) = writeStringMap("renamed_apps", map)

    private var cachedOverrides = "" to emptyMap<String, String>()

    var iconOverrides: Map<String, String>
        @Synchronized get() {
            val raw = sp.getString("icon_overrides", null).orEmpty()
            if (raw != cachedOverrides.first) cachedOverrides = raw to parseStringMap(raw)
            return cachedOverrides.second
        }
        set(map) = writeStringMap("icon_overrides", map)

    var focusCode: String
        get() = sp.getString("focus_code", "") ?: ""
        set(v) = sp.edit().putString("focus_code", v).apply()

    var pagerEnabled: Boolean
        get() = sp.getBoolean("pager_enabled", true)
        set(v) = sp.edit().putBoolean("pager_enabled", v).apply()

    var pagerShowMessageText: Boolean
        get() = sp.getBoolean("pager_show_text", true)
        set(v) = sp.edit().putBoolean("pager_show_text", v).apply()

    var pagerCountdown: Boolean
        get() = sp.getBoolean("pager_countdown", false)
        set(v) = sp.edit().putBoolean("pager_countdown", v).apply()

    var extraZones: List<String>
        get() {
            val raw = sp.getString("extra_zones", "") ?: ""
            if (raw.isEmpty()) return emptyList()
            return raw.split('\n').filter { it.isNotEmpty() }
        }
        set(list) = sp.edit().putString("extra_zones", list.joinToString("\n")).apply()

    var tempUnit: TempUnit
        get() = TempUnit.fromKey(sp.getString("temp_unit", TempUnit.BOTH.key))
        set(v) = sp.edit().putString("temp_unit", v.key).apply()

    var weatherEnabled: Boolean
        get() = sp.getBoolean("weather_enabled", true)
        set(v) = sp.edit().putBoolean("weather_enabled", v).apply()

    var showPhoneTemp: Boolean
        get() = sp.getBoolean("show_phone_temp", true)
        set(v) = sp.edit().putBoolean("show_phone_temp", v).apply()

    var weatherLat: Float
        get() = sp.getFloat("weather_lat", 22.57f)
        set(v) = sp.edit().putFloat("weather_lat", v).apply()

    var weatherLon: Float
        get() = sp.getFloat("weather_lon", 88.36f)
        set(v) = sp.edit().putFloat("weather_lon", v).apply()

    var weatherTempC: Float
        get() = sp.getFloat("weather_temp_c", Float.NaN)
        set(v) = sp.edit().putFloat("weather_temp_c", v).apply()

    var weatherCode: Int
        get() = sp.getInt("weather_code", -1)
        set(v) = sp.edit().putInt("weather_code", v).apply()

    var weatherHumidity: Int
        get() = sp.getInt("weather_hum", -1)
        set(v) = sp.edit().putInt("weather_hum", v).apply()

    var weatherWindKmh: Float
        get() = sp.getFloat("weather_wind", Float.NaN)
        set(v) = sp.edit().putFloat("weather_wind", v).apply()

    var weatherHighC: Float
        get() = sp.getFloat("weather_hi_c", Float.NaN)
        set(v) = sp.edit().putFloat("weather_hi_c", v).apply()

    var weatherLowC: Float
        get() = sp.getFloat("weather_lo_c", Float.NaN)
        set(v) = sp.edit().putFloat("weather_lo_c", v).apply()

    var weatherTimestampMs: Long
        get() = sp.getLong("weather_ts", 0L)
        set(v) = sp.edit().putLong("weather_ts", v).apply()

    var stepsDate: String
        get() = sp.getString("steps_date", "") ?: ""
        set(v) = sp.edit().putString("steps_date", v).apply()

    var stepsBaseline: Long
        get() = sp.getLong("steps_baseline", -1L)
        set(v) = sp.edit().putLong("steps_baseline", v).apply()

    var stepsLastSensor: Long
        get() = sp.getLong("steps_last", -1L)
        set(v) = sp.edit().putLong("steps_last", v).apply()

    var stepsOffset: Long
        get() = sp.getLong("steps_offset", 0L)
        set(v) = sp.edit().putLong("steps_offset", v).apply()

    var stepsToday: Long
        get() = sp.getLong("steps_today", -1L)
        set(v) = sp.edit().putLong("steps_today", v).apply()

    var askedActivityPerm: Boolean
        get() = sp.getBoolean("asked_activity", false)
        set(v) = sp.edit().putBoolean("asked_activity", v).apply()

    var homeSearchEnabled: Boolean
        get() = sp.getBoolean("home_search", true)
        set(v) = sp.edit().putBoolean("home_search", v).apply()

    var drawerSearchEnabled: Boolean
        get() = sp.getBoolean("drawer_search", false)
        set(v) = sp.edit().putBoolean("drawer_search", v).apply()

    var searchFilesEnabled: Boolean
        get() = sp.getBoolean("search_files", false)
        set(v) = sp.edit().putBoolean("search_files", v).apply()

    var healthPageIdx: Int
        get() = sp.getInt("health_page_idx", 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt("health_page_idx", v.coerceIn(0, 2)).apply()

    var hcStepsDate: String
        get() = sp.getString("hc_steps_date", "") ?: ""
        set(v) = sp.edit().putString("hc_steps_date", v).apply()

    var hcStepsValue: Long
        get() = sp.getLong("hc_steps_val", -1L)
        set(v) = sp.edit().putLong("hc_steps_val", v).apply()

    var hcStepsSensorMark: Long
        get() = sp.getLong("hc_steps_sensor_mark", -1L)
        set(v) = sp.edit().putLong("hc_steps_sensor_mark", v).apply()

    var notifHourlyDate: String
        get() = sp.getString("notif_hour_date", "") ?: ""
        set(v) = sp.edit().putString("notif_hour_date", v).apply()

    var notifHourlyCsv: String
        get() = sp.getString("notif_hour_csv", "") ?: ""
        set(v) = sp.edit().putString("notif_hour_csv", v).apply()

    var notifDailyHistory: Map<String, String>
        get() = readStringMap("notif_daily_map")
        set(map) = writeStringMap("notif_daily_map", map)

    var notifAppDate: String
        get() = sp.getString("notif_app_date", "") ?: ""
        set(v) = sp.edit().putString("notif_app_date", v).apply()

    var notifAppCounts: Map<String, String>
        get() = readStringMap("notif_app_map")
        set(map) = writeStringMap("notif_app_map", map)

    var batLastLevel: Int
        get() = sp.getInt("bat_last_lvl", -1)
        set(v) = sp.edit().putInt("bat_last_lvl", v).apply()

    var batLastDate: String
        get() = sp.getString("bat_last_date", "") ?: ""
        set(v) = sp.edit().putString("bat_last_date", v).apply()

    var batDailyDrainMap: Map<String, String>
        get() = readStringMap("bat_drain_map")
        set(map) = writeStringMap("bat_drain_map", map)

    var batDailyChargeMap: Map<String, String>
        get() = readStringMap("bat_charge_map")
        set(map) = writeStringMap("bat_charge_map", map)

    var batDailyScreenDrainMap: Map<String, String>
        get() = readStringMap("bat_scr_drain_map")
        set(map) = writeStringMap("bat_scr_drain_map", map)

    var batteryRatedCapMah: Int
        get() = sp.getInt("bat_rated_cap", 0).coerceAtLeast(0)
        set(v) = sp.edit().putInt("bat_rated_cap", v.coerceAtLeast(0)).apply()

    var batteryStartDate: String
        get() = sp.getString("bat_start_date", "") ?: ""
        set(v) = sp.edit().putString("bat_start_date", v).apply()

    var multiPageEnabled: Boolean
        get() = sp.getBoolean("multi_page_home", false)
        set(v) = sp.edit().putBoolean("multi_page_home", v).apply()

    var homePageCount: Int
        get() = sp.getInt("home_page_count", 2).coerceIn(2, 5)
        set(v) = sp.edit().putInt("home_page_count", v.coerceIn(2, 5)).apply()

    var homeAppsAlignBottom: Boolean
        get() = sp.getBoolean("home_apps_bottom", false)
        set(v) = sp.edit().putBoolean("home_apps_bottom", v).apply()

    var homeEditEnabled: Boolean
        get() = sp.getBoolean("home_edit_mode", false)
        set(v) = sp.edit().putBoolean("home_edit_mode", v).apply()

    var appDrawerEnabled: Boolean
        get() = sp.getBoolean("app_drawer_enabled", true)
        set(v) = sp.edit().putBoolean("app_drawer_enabled", v).apply()

    var widgetPlacements: List<WidgetPlacement>
        get() = WidgetCodec.decode(sp.getString("home_widgets", null))
        set(list) = sp.edit().putString("home_widgets", WidgetCodec.encode(list)).apply()

    var widgetNoteText: String
        get() = sp.getString("widget_note", "") ?: ""
        set(v) = sp.edit().putString("widget_note", v).apply()

    var widgetDefaultBg: Int
        get() = sp.getInt("w_def_bg", 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt("w_def_bg", v.coerceIn(0, 2)).apply()

    var widgetDefaultBorder: Int
        get() = sp.getInt("w_def_border", 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt("w_def_border", v.coerceIn(0, 2)).apply()

    var widgetDefaultVis: Int
        get() = sp.getInt("w_def_vis", 1).coerceIn(0, 2)
        set(v) = sp.edit().putInt("w_def_vis", v.coerceIn(0, 2)).apply()

    var focusTimerEndMs: Long
        get() = sp.getLong("focus_timer_end", 0L)
        set(v) = sp.edit().putLong("focus_timer_end", v).apply()

    var focusTimerRemainingMs: Long
        get() = sp.getLong("focus_timer_rem", 25L * 60_000L).coerceAtLeast(0L)
        set(v) = sp.edit().putLong("focus_timer_rem", v.coerceAtLeast(0L)).apply()

    fun extraHomeApps(page: Int): List<String> {
        if (page <= 0) return essentials
        val raw = sp.getString("home_apps_p_$page", "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split('\n').filter { it.isNotEmpty() }
    }

    fun setExtraHomeApps(page: Int, list: List<String>) {
        if (page <= 0) {
            essentials = list
        } else {
            sp.edit().putString("home_apps_p_$page", list.joinToString("\n")).apply()
        }
    }

    /** Reorders Home tabs (both per-tab apps & widget placements) atomically and auto-saves. */
    fun moveHomeTab(fromPage: Int, toPage: Int, totalTabs: Int) {
        if (totalTabs <= 1 || fromPage !in 0 until totalTabs || toPage !in 0 until totalTabs || fromPage == toPage) return
        val oldApps = Array(totalTabs) { p -> extraHomeApps(p) }
        val order = (0 until totalTabs).toMutableList()
        val moved = order.removeAt(fromPage)
        order.add(toPage, moved)
        for (newP in 0 until totalTabs) {
            setExtraHomeApps(newP, oldApps[order[newP]])
        }
        val perm = TabReorderMath.permutationMap(fromPage, toPage, totalTabs)
        val updatedWidgets = widgetPlacements.map { w ->
            if (w.page in 0 until totalTabs) w.copy(page = perm[w.page]) else w
        }
        widgetPlacements = updatedWidgets
    }

    var appLibraryCols: Int
        get() = sp.getInt("lib_cols", 2).coerceIn(2, 3)
        set(v) = sp.edit().putInt("lib_cols", v.coerceIn(2, 3)).apply()

    var appLibraryLogoStyle: FolderLogoStyle
        get() = FolderLogoStyle.fromKey(sp.getString("lib_logo_style", FolderLogoStyle.FADED_MONO.key))
        set(v) = sp.edit().putString("lib_logo_style", v.key).apply()

    var appLibraryShowTitles: Boolean
        get() = sp.getBoolean("lib_show_titles", true)
        set(v) = sp.edit().putBoolean("lib_show_titles", v).apply()

    var customFolders: List<String>
        get() {
            val raw = sp.getString("lib_custom_folders", "") ?: ""
            if (raw.isEmpty()) return emptyList()
            return raw.split('\n').filter { it.isNotEmpty() }
        }
        set(list) = sp.edit().putString("lib_custom_folders", list.distinct().joinToString("\n")).apply()

    var customFolderNames: Map<String, String>
        get() = readStringMap("lib_folder_names")
        set(map) = writeStringMap("lib_folder_names", map)

    var appFolderOverrides: Map<String, String>
        get() = readStringMap("lib_app_folder_map")
        set(map) = writeStringMap("lib_app_folder_map", map)

    var folderOrder: List<String>
        get() {
            val raw = sp.getString("lib_folder_order", "") ?: ""
            if (raw.isEmpty()) return emptyList()
            return raw.split('\n').filter { it.isNotEmpty() }
        }
        set(list) = sp.edit().putString("lib_folder_order", list.distinct().joinToString("\n")).apply()

    var hiddenFolders: Set<String>
        get() = sp.getStringSet("lib_hidden_folders", emptySet())?.toSet() ?: emptySet()
        set(set) = sp.edit().putStringSet("lib_hidden_folders", set.toSet()).apply()

    // This opt-in belongs to this device. A backup never activates camera controls.
    var handBindings: Map<String, String>
        get() = if (sp.contains("hand_bindings")) readStringMap("hand_bindings") else HandCommands.defaults
        set(value) = writeStringMap("hand_bindings", value)

    var qrApp: String?
        get() = sp.getString("qr_app", null)
        set(value) = sp.edit().putString("qr_app", value).apply()

    var qrPaymentsOnly: Boolean
        get() = sp.getBoolean("qr_upi_only", true)
        set(value) = sp.edit().putBoolean("qr_upi_only", value).apply()

    var handButtonEnabled: Boolean
        get() = sp.getBoolean("hand_button", false)
        set(v) = sp.edit().putBoolean("hand_button", v).apply()

    var drawPadEnabled: Boolean
        get() = sp.getBoolean("draw_pad_enabled", true)
        set(v) = sp.edit().putBoolean("draw_pad_enabled", v).apply()

    var drawPadHintShown: Boolean
        get() = sp.getBoolean("draw_pad_hint", true)
        set(v) = sp.edit().putBoolean("draw_pad_hint", v).apply()

    var drawShortcutsInit: Boolean
        get() = sp.getBoolean("draw_shortcuts_init", false)
        set(v) = sp.edit().putBoolean("draw_shortcuts_init", v).apply()

    /** Letter ("P", "W", "C", "I", ...) -> AppEntry.key ("pkg/cls") or "ACTION_DIAL". */
    var drawShortcuts: Map<String, String>
        get() = readStringMap("draw_shortcuts_map")
        set(map) = writeStringMap("draw_shortcuts_map", map)

    /** Optional user-recorded custom polyline templates: letter -> encoded stroke string. */
    var customDrawTemplates: Map<String, String>
        get() = readStringMap("draw_custom_templates")
        set(map) = writeStringMap("draw_custom_templates", map)

    private fun readStringMap(key: String): Map<String, String> {
        val raw = sp.getString(key, null) ?: return emptyMap()
        return parseStringMap(raw)
    }

    private fun parseStringMap(raw: String): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        return try {
            val json = JSONObject(raw)
            val out = LinkedHashMap<String, String>(json.length())
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = json.optString(k, "")
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun writeStringMap(key: String, map: Map<String, String>) {
        val json = JSONObject()
        for ((k, v) in map) {
            json.put(k, v)
        }
        sp.edit().putString(key, json.toString()).apply()
    }
}

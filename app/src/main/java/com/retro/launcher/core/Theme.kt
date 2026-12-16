package com.retro.launcher.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Shader
import android.util.DisplayMetrics
import android.util.TypedValue
import kotlin.math.roundToInt

data class ThemeSpec(
    val id: String,
    val label: String,
    val note: String?,
    val bg: Int,
    val fg: Int,
    val dim: Int,
    val fillDot: Int,
    val ink: Int,
    val homeLabel: Int,
    val pagerBg: Int,
    val pagerFrame: Int,
    val pagerFrameBorder: Int,
    val lcd: Int,
    val lcdDot: Int,
    val lcdInk: Int,
    val pagerBtn: Int,
    val pagerBtnShadow: Int,
    val pagerBtnDimText: Int,
    val pagerLeaveText: Int,
    val homeDesign: HomeDesign = HomeDesign.ORGANIZER,
    val pairedBackdropId: String? = null,
)

/** Pure Kotlin color math (unit-testable without Android framework stubs). */
object ColorMath {
    fun transform(color: Int, lightSurface: Boolean, tintStep: Int, contrastStep: Int): Int {
        if (tintStep == 0 && contrastStep == 0) return color
        var r = ((color shr 16) and 0xFF).toFloat()
        var g = ((color shr 8) and 0xFF).toFloat()
        var b = (color and 0xFF).toFloat()

        if (contrastStep > 0) {
            val strength = (contrastStep / 10f) * 0.55f
            val mid = if (lightSurface) 118f else 120f
            r = (mid + (r - mid) * (1f + strength)).coerceIn(0f, 255f)
            g = (mid + (g - mid) * (1f + strength)).coerceIn(0f, 255f)
            b = (mid + (b - mid) * (1f + strength)).coerceIn(0f, 255f)
        }

        if (tintStep > 0) {
            val t = tintStep / 10f
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val scale = (0.35f + 0.65f * (luma / 255f))
            r = (r + 36f * t * scale).coerceIn(0f, 255f)
            g = (g + 12f * t * scale).coerceIn(0f, 255f)
            b = (b - 42f * t * scale).coerceIn(0f, 255f)
        }

        val ri = r.roundToInt() and 0xFF
        val gi = g.roundToInt() and 0xFF
        val bi = b.roundToInt() and 0xFF
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    fun blend(a: Int, b: Int, frac: Float): Int {
        val f = frac.coerceIn(0f, 1f)
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar * (1f - f) + br * f).roundToInt() and 0xFF
        val g = (ag * (1f - f) + bg * f).roundToInt() and 0xFF
        val bl = (ab * (1f - f) + bb * f).roundToInt() and 0xFF
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }
}

/** Pure Kotlin registry of built-in theme palettes (unit-testable without Paint stubs). */
object ThemeCatalog {
    private fun spec(
        id: String,
        label: String,
        note: String?,
        bg: Int,
        fg: Int,
        dim: Int,
        fillDot: Int,
        ink: Int,
        homeLabel: Int = dim,
        lcd: Int = fg,
        lcdDot: Int = fillDot,
        lcdInk: Int = ink,
        homeDesign: HomeDesign = HomeDesign.ORGANIZER,
        pairedBackdropId: String? = null,
    ) = ThemeSpec(
        id = id,
        label = label,
        note = note,
        bg = bg,
        fg = fg,
        dim = dim,
        fillDot = fillDot,
        ink = ink,
        homeLabel = homeLabel,
        pagerBg = 0xFF212121.toInt(),
        pagerFrame = 0xFF2B2B2B.toInt(),
        pagerFrameBorder = 0xFF4A4A4A.toInt(),
        lcd = lcd,
        lcdDot = lcdDot,
        lcdInk = lcdInk,
        pagerBtn = 0xFF3A3A3A.toInt(),
        pagerBtnShadow = 0xFF151515.toInt(),
        pagerBtnDimText = 0xFF666761.toInt(),
        pagerLeaveText = 0xFF7A7B74.toInt(),
        homeDesign = homeDesign,
        pairedBackdropId = pairedBackdropId,
    )

    private fun oledSpec(
        id: String,
        label: String,
        note: String,
        fg: Int,
        dim: Int,
        homeDesign: HomeDesign,
        pairedBackdropId: String,
        bg: Int = 0xFF000000.toInt(),
    ) = ThemeSpec(
        id = id,
        label = label,
        note = note,
        bg = bg,
        fg = fg,
        dim = dim,
        fillDot = dim,
        ink = 0xFF000000.toInt(),
        homeLabel = fg,
        pagerBg = bg,
        pagerFrame = 0xFF141414.toInt(),
        pagerFrameBorder = dim,
        lcd = fg,
        lcdDot = dim,
        lcdInk = 0xFF000000.toInt(),
        pagerBtn = 0xFF1F1F1F.toInt(),
        pagerBtnShadow = 0xFF000000.toInt(),
        pagerBtnDimText = dim,
        pagerLeaveText = dim,
        homeDesign = homeDesign,
        pairedBackdropId = pairedBackdropId,
    )

    val studioThemes = listOf(
        spec("cinema", "Matinee", "Flip clock and cinema frames", 0xFF201418.toInt(), 0xFFFFEDC6.toInt(),
            0xFFFF8573.toInt(), 0xFFFF8573.toInt(), 0xFF201418.toInt(), homeLabel = 0xFFFFEDC6.toInt(),
            homeDesign = HomeDesign.CINEMA, pairedBackdropId = "shutter"),
        spec("sail", "Regatta", "Apps rise and fall in gentle waves", 0xFF092937.toInt(), 0xFFB4F7FF.toInt(),
            0xFFFFD185.toInt(), 0xFFFFD185.toInt(), 0xFF092937.toInt(), homeLabel = 0xFFB4F7FF.toInt(),
            homeDesign = HomeDesign.SAIL, pairedBackdropId = "sailing"),
        spec("groove", "Blue Note", "Turntable clock and paired tracks", 0xFF1C183B.toInt(), 0xFFFBD885.toInt(),
            0xFFCAAEFF.toInt(), 0xFFCAAEFF.toInt(), 0xFF1C183B.toInt(), homeLabel = 0xFFFBD885.toInt(),
            homeDesign = HomeDesign.GROOVE, pairedBackdropId = "trumpet"),
        spec("paperfold", "Persimmon", "Stacked time and folded corners", 0xFF35180F.toInt(), 0xFFFFE6CB.toInt(),
            0xFFFF986B.toInt(), 0xFFFF986B.toInt(), 0xFF35180F.toInt(), homeLabel = 0xFFFFE6CB.toInt(),
            homeDesign = HomeDesign.PAPERFOLD, pairedBackdropId = "crane"),
        spec("prism", "Ultraviolet", "Interlocking rows of diamonds", 0xFF190D33.toInt(), 0xFFF6CEFF.toInt(),
            0xFF91EEFF.toInt(), 0xFF91EEFF.toInt(), 0xFF190D33.toInt(), homeLabel = 0xFFF6CEFF.toInt(),
            homeDesign = HomeDesign.PRISM, pairedBackdropId = "gem"),
        spec("verse", "Mulberry", "Time in words and a quiet type index", 0xFF291627.toInt(), 0xFFF7C4DE.toInt(),
            0xFFDFCC91.toInt(), 0xFFDFCC91.toInt(), 0xFF291627.toInt(), homeLabel = 0xFFF7C4DE.toInt(),
            homeDesign = HomeDesign.VERSE, pairedBackdropId = "quill"),
        spec("garden", "Matcha", "Arched windows and growing vines", 0xFF102B1C.toInt(), 0xFFD9F8AC.toInt(),
            0xFFFAD3A9.toInt(), 0xFFFAD3A9.toInt(), 0xFF102B1C.toInt(), homeLabel = 0xFFD9F8AC.toInt(),
            homeDesign = HomeDesign.GARDEN, pairedBackdropId = "sprig"),
        spec("lunar", "Eclipse", "A crescent and curved app rows", 0xFF10142B.toInt(), 0xFFEAEAFF.toInt(),
            0xFFAAACFA.toInt(), 0xFFAAACFA.toInt(), 0xFF10142B.toInt(), homeLabel = 0xFFEAEAFF.toInt(),
            homeDesign = HomeDesign.LUNAR, pairedBackdropId = "eclipse"),
        spec("trail", "Base Camp", "Mountain clock and zigzag shortcuts", 0xFF202522.toInt(), 0xFFFFEBAF.toInt(),
            0xFFF7A765.toInt(), 0xFFF7A765.toInt(), 0xFF202522.toInt(), homeLabel = 0xFFFFEBAF.toInt(),
            homeDesign = HomeDesign.TRAIL, pairedBackdropId = "camp"),
        spec("pulse", "Laser Club", "Digital time and a compact pad bank", 0xFF041B1B.toInt(), 0xFF51FFD5.toInt(),
            0xFFFF8AB9.toInt(), 0xFFFF8AB9.toInt(), 0xFF041B1B.toInt(), homeLabel = 0xFF51FFD5.toInt(),
            homeDesign = HomeDesign.PULSE, pairedBackdropId = "tunnel"),
    )

    val signatureThemes = listOf(
        spec("signal", "Signal", "Bold type and vermilion", 0xFF171717.toInt(), 0xFFFFF4DB.toInt(),
            0xFFFF633E.toInt(), 0xFFECC6A2.toInt(), 0xFF161616.toInt(), homeLabel = 0xFFFFF4DB.toInt(),
            homeDesign = HomeDesign.POSTER, pairedBackdropId = "plain"),
        spec("meridian", "Meridian", "Midnight blue and lime", 0xFF0A1830.toInt(), 0xFFE1F3FF.toInt(),
            0xFFD6FA70.toInt(), 0xFF9ACACF.toInt(), 0xFF071225.toInt(), homeLabel = 0xFFE1F3FF.toInt(),
            homeDesign = HomeDesign.DIAL, pairedBackdropId = "stars"),
        spec("fig", "Fig & Linen", "Plum and soft linen", 0xFF301D2B.toInt(), 0xFFFFF0D2.toInt(),
            0xFFE3AC97.toInt(), 0xFFE9C8B3.toInt(), 0xFF301D2B.toInt(), homeLabel = 0xFFFFF0D2.toInt(),
            homeDesign = HomeDesign.ALMANAC, pairedBackdropId = "plain"),
    )

    val featuredThemes = listOf(
        spec("perigee", "Perigee", "Lilac and apricot", 0xFF15132D.toInt(), 0xFFE2D5FF.toInt(),
            0xFFFFB585.toInt(), 0xFFFFB585.toInt(), 0xFF15132D.toInt(), homeLabel = 0xFFE2D5FF.toInt(),
            homeDesign = HomeDesign.ORBITAL, pairedBackdropId = "saturn"),
        spec("switchyard", "Switchyard", "Signal yellow on asphalt", 0xFF191D21.toInt(), 0xFFFFE266.toInt(),
            0xFFB3C4CD.toInt(), 0xFFB3C4CD.toInt(), 0xFF191D21.toInt(), homeLabel = 0xFFFFE266.toInt(),
            homeDesign = HomeDesign.RAIL_LEFT, pairedBackdropId = "transit"),
        spec("lagoon", "Lagoon", "Aqua and sea glass", 0xFF052D38.toInt(), 0xFF9AFAF0.toInt(),
            0xFF81BFE6.toInt(), 0xFF81BFE6.toInt(), 0xFF052D38.toInt(), homeLabel = 0xFF9AFAF0.toInt(),
            homeDesign = HomeDesign.BOTTOM_HUD, pairedBackdropId = "tide"),
        spec("hibiscus", "Hibiscus", "Peach and rose", 0xFF391A30.toInt(), 0xFFFFE0BE.toInt(),
            0xFFFF94B1.toInt(), 0xFFFF94B1.toInt(), 0xFF391A30.toInt(), homeLabel = 0xFFFFE0BE.toInt(),
            homeDesign = HomeDesign.CAPSULE_MOD, pairedBackdropId = "bloom"),
        spec("afterburn", "Afterburn", "Tangerine and ice blue", 0xFF121D32.toInt(), 0xFFFFAF73.toInt(),
            0xFF99D9FC.toInt(), 0xFF99D9FC.toInt(), 0xFF121D32.toInt(), homeLabel = 0xFFFFAF73.toInt(),
            homeDesign = HomeDesign.NOTCH_DECK, pairedBackdropId = "runway"),
        spec("canopy", "Canopy", "Citrus and fern", 0xFF102B25.toInt(), 0xFFE0F694.toInt(),
            0xFF83D6A9.toInt(), 0xFF83D6A9.toInt(), 0xFF102B25.toInt(), homeLabel = 0xFFE0F694.toInt(),
            homeDesign = HomeDesign.RETICLE, pairedBackdropId = "pine"),
        spec("sundial", "Sundial", "Champagne and copper", 0xFF342318.toInt(), 0xFFFFF1C4.toInt(),
            0xFFF1AA76.toInt(), 0xFFF1AA76.toInt(), 0xFF342318.toInt(), homeLabel = 0xFFFFF1C4.toInt(),
            homeDesign = HomeDesign.GAZETTE, pairedBackdropId = "arcade"),
        spec("mixtape", "Mixtape", "Pink and electric cyan", 0xFF210F37.toInt(), 0xFFFFB7E9.toInt(),
            0xFF6EE5F6.toInt(), 0xFF6EE5F6.toInt(), 0xFF210F37.toInt(), homeLabel = 0xFFFFB7E9.toInt(),
            homeDesign = HomeDesign.CASSETTE, pairedBackdropId = "stereo"),
    )

    val ALL: List<ThemeSpec> = listOf(
        spec("classic", "Classic", "The organizer LCD", 0xFF393938.toInt(), 0xFFB8BAAD.toInt(), 0xFF8C8D85.toInt(), 0xFFA4A699.toInt(), 0xFF2B2B2A.toInt(), 0xFFA6A89C.toInt(), 0xFFB3B6A9.toInt(), 0xFFA7AA9D.toInt(), 0xFF1E1E1C.toInt(), homeDesign = HomeDesign.ORGANIZER),
        spec("amber", "Amber", "Warm orange glow", 0xFF2C261F.toInt(), 0xFFE2A63F.toInt(), 0xFFA67B35.toInt(), 0xFFC78F32.toInt(), 0xFF2E1B06.toInt(), 0xFFC99746.toInt(), homeDesign = HomeDesign.DASHBOARD),
        spec("backlight", "Backlight", "Blue-green night light", 0xFF24302D.toInt(), 0xFF86D8C0.toInt(), 0xFF5A9C89.toInt(), 0xFF6EC0A8.toInt(), 0xFF0E2620.toInt(), 0xFF78C2AC.toInt(), homeDesign = HomeDesign.SPLIT_DECK),
        spec("ice", "Ice", "Cool blue-white", 0xFF2B323A.toInt(), 0xFFC4D3E3.toInt(), 0xFF8896A6.toInt(), 0xFFA9B9CA.toInt(), 0xFF151F2B.toInt(), 0xFFB0C0D1.toInt(), homeDesign = HomeDesign.MATRIX_TAGS),
        spec("paper", "Paper", "Black and white", 0xFF2E2E2C.toInt(), 0xFFEDEBE4.toInt(), 0xFFA2A19B.toInt(), 0xFFD4D2CB.toInt(), 0xFF191918.toInt(), 0xFFD6D4CD.toInt(), homeDesign = HomeDesign.TYPEWRITER),
        spec("terminal", "Terminal", "Phosphor green", 0xFF1F2821.toInt(), 0xFF6CE887.toInt(), 0xFF47A15B.toInt(), 0xFF59C971.toInt(), 0xFF09210F.toInt(), 0xFF5DC774.toInt(), homeDesign = HomeDesign.TERMINAL),
        spec("crash", "Crash", "Blue and gray", 0xFF1B2147.toInt(), 0xFFBFC2CC.toInt(), 0xFF858B9E.toInt(), 0xFFA4A8B4.toInt(), 0xFF0000BD.toInt(), 0xFFACB0BC.toInt(), homeDesign = HomeDesign.BLUEPRINT),
        spec("pocket", "Pocket", "Green screens in a gray case", 0xFF373833.toInt(), 0xFFC0CB61.toInt(), 0xFF8C9448.toInt(), 0xFFA9B352.toInt(), 0xFF21260D.toInt(), 0xFFB0BA59.toInt(), homeDesign = HomeDesign.POCKET_WATCH),
        spec("color", "Color", "Early color screen", 0xFF2B2E36.toInt(), 0xFFE3E6ED.toInt(), 0xFF99A0AE.toInt(), 0xFFC6CBD4.toInt(), 0xFF1B202C.toInt(), 0xFFCDD1DA.toInt(), homeDesign = HomeDesign.TELETEXT),
        spec("phosphor", "Orange CRT", "Warm plasma display", 0xFF211A18.toInt(), 0xFFFF8C52.toInt(), 0xFF9E5A38.toInt(), 0xFFD17344.toInt(), 0xFF261108.toInt(), 0xFFC27248.toInt(), homeDesign = HomeDesign.CRT_BEZEL),
        spec("indigo", "Indigo", "Late-night e-reader", 0xFF1A1D2B.toInt(), 0xFFB9C2F0.toInt(), 0xFF767FA8.toInt(), 0xFF97A1D4.toInt(), 0xFF121521.toInt(), 0xFF9EA7D6.toInt(), homeDesign = HomeDesign.TEXT_ONLY),
        spec("sepia", "Sepia", "Vintage field journal", 0xFF2B241D.toInt(), 0xFFDFD1B4.toInt(), 0xFF998C72.toInt(), 0xFFBEB094.toInt(), 0xFF211912.toInt(), 0xFFB5A78A.toInt(), homeDesign = HomeDesign.CASSETTE),
        spec("cobalt", "Cobalt", "Blueprint & CAD", 0xFF132442.toInt(), 0xFFDCEBFF.toInt(), 0xFF7697C2.toInt(), 0xFFA6C3EB.toInt(), 0xFF0D1930.toInt(), 0xFFA8C4EA.toInt(), homeDesign = HomeDesign.BLUEPRINT),
        spec("crimson", "Virtual", "Red LED visor", 0xFF1C0E11.toInt(), 0xFFF25C69.toInt(), 0xFF963D45.toInt(), 0xFFC44A55.toInt(), 0xFF1E0709.toInt(), 0xFFBD535C.toInt(), homeDesign = HomeDesign.CRT_BEZEL),
        spec("mint", "Gameboy", "Olive handheld LCD", 0xFF202920.toInt(), 0xFFCBE8B8.toInt(), 0xFF799669.toInt(), 0xFFA3C291.toInt(), 0xFF131C13.toInt(), 0xFFA3BF91.toInt(), homeDesign = HomeDesign.HANDHELD),
        ThemeSpec(
            id = "black",
            label = "Black",
            note = "Recommended for battery (AMOLED)",
            bg = 0xFF000000.toInt(),
            fg = 0xFFB8BAAD.toInt(),
            dim = 0xFF8C8D85.toInt(),
            fillDot = 0xFFA4A699.toInt(),
            ink = 0xFF000000.toInt(),
            homeLabel = 0xFFA6A89C.toInt(),
            pagerBg = 0xFF000000.toInt(),
            pagerFrame = 0xFF1E1E1E.toInt(),
            pagerFrameBorder = 0xFF4A4A4A.toInt(),
            lcd = 0xFFB3B6A9.toInt(),
            lcdDot = 0xFFA7AA9D.toInt(),
            lcdInk = 0xFF1E1E1C.toInt(),
            pagerBtn = 0xFF333333.toInt(),
            pagerBtnShadow = 0xFF111111.toInt(),
            pagerBtnDimText = 0xFF666761.toInt(),
            pagerLeaveText = 0xFF7A7B74.toInt(),
            homeDesign = HomeDesign.GAZETTE,
        ),
        oledSpec("onyx_spectrum", "Stealth LED", "Pure OLED black · Spectrum LED wall", 0xFFC8CAC0.toInt(), 0xFF7A7D74.toInt(), HomeDesign.TEXT_ONLY, "spectrum"),
        oledSpec("amoled_phosphor", "Matrix OLED", "Pure black · Green bitfield", 0xFF68E88A.toInt(), 0xFF348A4C.toInt(), HomeDesign.TEXT_ONLY, "matrix"),
        oledSpec("amoled_amber", "Amber Synth", "Pure black · Warm amber wave", 0xFFFFB24A.toInt(), 0xFF9E6822.toInt(), HomeDesign.MATRIX_TAGS, "waves"),
        oledSpec("amoled_ruby", "Crimson Dark", "Pure black · Red equalizer", 0xFFFF5C6A.toInt(), 0xFF8E2B35.toInt(), HomeDesign.TYPEWRITER, "equaliser"),
        oledSpec("amoled_ice", "Cyber Ice", "Pure black · Cyan retro grid", 0xFF82E9FF.toInt(), 0xFF3B7F8F.toInt(), HomeDesign.TERMINAL, "grid"),
        oledSpec("stealth_gold", "Gold Dust", "Charcoal OLED · Warm brass", 0xFFE6CA7E.toInt(), 0xFF877647.toInt(), HomeDesign.GAZETTE, "stars", bg = 0xFF0A0A09.toInt()),
        oledSpec("void_lavender", "Lavender Void", "Pure black · Pastel lilac tiles", 0xFFD4C6FF.toInt(), 0xFF74689E.toInt(), HomeDesign.POCKET_WATCH, "blocks"),
        oledSpec("mono_wire", "Graphite Wire", "Matte obsidian · Architectural grid", 0xFFDCDFE3.toInt(), 0xFF7A7E86.toInt(), HomeDesign.SPLIT_DECK, "terminal_grid", bg = 0xFF101113.toInt()),
    ) + featuredThemes + signatureThemes + studioThemes

    fun resolveHomeDesign(themeId: String, overrideKey: String?): HomeDesign =
        HomeDesign.fromKey(overrideKey) ?: (ALL.firstOrNull { it.id == themeId } ?: ALL.first()).homeDesign
}

/**
 * Single source of truth for colors, typography sizes, spacing metrics, and pre-allocated shaders/paints.
 * Every View reads tokens from here; never hard-code colors or dp constants inside a View.
 */
object Theme {
    private val specs = LinkedHashMap<String, ThemeSpec>()

    init {
        for (s in ThemeCatalog.ALL) {
            registerTheme(s)
        }
    }

    fun registerTheme(spec: ThemeSpec) {
        specs[spec.id] = spec
    }

    fun allThemes(): List<ThemeSpec> = specs.values.toList()

    fun findTheme(id: String): ThemeSpec = specs[id] ?: specs.getValue("classic")

    // Resolved active palette tokens
    var activeSpec: ThemeSpec = specs.getValue("classic")
        private set
    var isLight: Boolean = false
        private set
    var iconStyle: IconStyle = IconStyle.PIXEL
        private set
    var homeDesign: HomeDesign = HomeDesign.ORGANIZER
        private set

    fun resolveHomeDesign(themeId: String, overrideKey: String?): HomeDesign =
        HomeDesign.fromKey(overrideKey) ?: specs[themeId]?.homeDesign ?: ThemeCatalog.resolveHomeDesign(themeId, overrideKey)

    var bg: Int = activeSpec.bg
        private set
    var fg: Int = activeSpec.fg
        private set
    var dim: Int = activeSpec.dim
        private set
    var fillBase: Int = activeSpec.fg
        private set
    var fillDot: Int = activeSpec.fillDot
        private set
    var ink: Int = activeSpec.ink
        private set
    var homeLabel: Int = activeSpec.homeLabel
        private set
    var pagerBg: Int = activeSpec.pagerBg
        private set
    var pagerFrame: Int = activeSpec.pagerFrame
        private set
    var pagerFrameBorder: Int = activeSpec.pagerFrameBorder
        private set
    var lcd: Int = activeSpec.lcd
        private set
    var lcdDot: Int = activeSpec.lcdDot
        private set
    var lcdInk: Int = activeSpec.lcdInk
        private set
    var pagerBtn: Int = activeSpec.pagerBtn
        private set
    var pagerBtnShadow: Int = activeSpec.pagerBtnShadow
        private set
    var pagerBtnDimText: Int = activeSpec.pagerBtnDimText
        private set
    var pagerLeaveText: Int = activeSpec.pagerLeaveText
        private set

    // Pre-allocated shaders and shared paints
    lateinit var fillShader: BitmapShader
        private set
    lateinit var lcdShader: BitmapShader
        private set

    val bgPaint = Paint()
    val fgPaint = Paint()
    val fgStrokePaint = Paint().apply { style = Paint.Style.STROKE }
    val dimPaint = Paint()
    val fillPaint = Paint()
    val inkPaint = Paint()
    val lcdPaint = Paint()
    val lcdInkPaint = Paint()

    // Pixel-calibrated metrics (updated on initMetrics)
    var density: Float = 2.625f
        private set
    var borderPx: Float = 4f
        private set
    var homeMarginH: Float = 0f
        private set
    var screenMarginH: Float = 0f
        private set
    var cardPad: Float = 0f
        private set
    var cardGap: Float = 0f
        private set
    var rowHeight: Float = 0f
        private set
    var segHeight: Float = 0f
        private set
    var segGap: Float = 0f
        private set
    var stepperBtnSize: Float = 0f
        private set
    var stepperCellSize: Float = 0f
        private set
    var stepperCellGap: Float = 0f
        private set
    var toggleW: Float = 0f
        private set
    var toggleH: Float = 0f
        private set
    var dateChipH: Float = 0f
        private set
    var infoBoxH: Float = 0f
        private set
    var homeIconSize: Int = 96
        private set
    var essIconSize: Int = 48
        private set
    var homeRowPitch: Float = 0f
        private set
    var homeLabelGap: Float = 0f
        private set
    var bottomBarOffset: Float = 0f
        private set
    var bottomBarDitherW: Float = 0f
        private set
    var bottomBarDitherH: Float = 0f
        private set
    var minTouchPx: Float = 0f
        private set
    var pageDotSize: Float = 0f
        private set
    var dottedStep: Float = 0f
        private set

    // Text sizes in px
    var titleTextPx: Float = 0f
        private set
    var rowLabelTextPx: Float = 0f
        private set
    var rowValueTextPx: Float = 0f
        private set
    var helperTextPx: Float = 0f
        private set
    var homeLabelTextPx: Float = 0f
        private set
    var sectionLabelTextPx: Float = 0f
        private set
    var pixelBtnTextPx: Float = 0f
        private set
    var dateChipTextPx: Float = 0f
        private set
    var tempLineTextPx: Float = 0f
        private set
    var infoCaptionTextPx: Float = 0f
        private set
    var infoValueTextPx: Float = 0f
        private set
    var drawerRowTextPx: Float = 0f
        private set
    var drawerRailTextPx: Float = 0f
        private set
    var pagerTimeTextPx: Float = 0f
        private set

    private var dmCache: DisplayMetrics? = null
    private var ditherTile: Bitmap? = null
    private var lcdTile: Bitmap? = null

    fun initMetrics(context: Context) {
        val dm = context.resources.displayMetrics
        dmCache = dm
        density = dm.density

        borderPx = snap(1.5f).coerceAtLeast(2f)
        homeMarginH = snap(18f)
        screenMarginH = snap(20f)
        cardPad = snap(14f)
        cardGap = snap(14f)
        rowHeight = snap(46f)
        segHeight = snap(35f)
        segGap = snap(6f)
        stepperBtnSize = snap(35f)
        stepperCellSize = snap(20f)
        stepperCellGap = snap(3.5f)
        toggleW = snap(66f)
        toggleH = snap(20f)
        dateChipH = snap(27f)
        infoBoxH = snap(58f)
        homeIconSize = snapInt(36f)
        essIconSize = snapInt(18f)
        homeRowPitch = snap(81f)
        homeLabelGap = snap(6f)
        bottomBarOffset = snap(80f)
        bottomBarDitherW = snap(64f)
        bottomBarDitherH = snap(6f)
        minTouchPx = snap(48f)
        pageDotSize = snap(3.5f).coerceAtLeast(4f)
        dottedStep = snap(2f).coerceAtLeast(2f)

        titleTextPx = sp(19f)
        rowLabelTextPx = sp(13f)
        rowValueTextPx = sp(11.5f)
        helperTextPx = sp(11f)
        homeLabelTextPx = sp(10f)
        sectionLabelTextPx = sp(10f)
        pixelBtnTextPx = sp(11f)
        dateChipTextPx = sp(14f)
        tempLineTextPx = sp(14f)
        infoCaptionTextPx = sp(9.5f)
        infoValueTextPx = sp(15.5f)
        drawerRowTextPx = sp(15.5f)
        drawerRailTextPx = sp(9f)
        pagerTimeTextPx = sp(46f)
    }

    fun dp(v: Float): Float = v * density
    fun snap(v: Float): Float = (v * density).roundToInt().toFloat()
    fun snapInt(v: Float): Int = (v * density).roundToInt()

    fun sp(v: Float): Float {
        val dm = dmCache ?: return v * density
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, dm)
    }

    fun apply(prefs: Prefs, nowMillis: Long = System.currentTimeMillis(),
              preview: ThemeSpec? = null, previewDesign: HomeDesign? = null) {
        for (slot in 1..3) {
            val key = "palette_$slot"
            val colors = prefs.palette(slot)
            if (colors == null || !colors.readable()) {
                specs.remove(key)
                continue
            }
            registerTheme(findTheme("classic").copy(
                id = key, label = "Mix $slot", note = "Personal colours",
                bg = colors.background, ink = colors.background, fg = colors.foreground,
                dim = colors.accent, fillDot = colors.accent, homeLabel = colors.foreground,
                lcd = colors.foreground, lcdDot = colors.accent, lcdInk = colors.background,
            ))
        }
        val spec = preview ?: findTheme(prefs.themeId)
        activeSpec = spec
        iconStyle = prefs.iconStyle
        homeDesign = previewDesign ?: resolveHomeDesign(spec.id, prefs.homeDesignOverride)
        isLight = when (prefs.colorsMode) {
            ColorsMode.LIGHT -> true
            ColorsMode.DARK -> false
            ColorsMode.FOLLOW_SUN -> SunCalc.isDaylight(
                prefs.weatherLat.toDouble(),
                prefs.weatherLon.toDouble(),
                nowMillis
            )
        }
        val tint = prefs.tint
        val contrast = prefs.contrast

        val baseBg: Int
        val baseFg: Int
        val baseDim: Int
        val baseFillBase: Int
        val baseFillDot: Int
        val baseInk: Int
        val baseHomeLabel: Int

        if (!isLight) {
            baseBg = spec.bg
            baseFg = spec.fg
            baseDim = spec.dim
            baseFillBase = spec.fg
            baseFillDot = spec.fillDot
            baseInk = spec.ink
            baseHomeLabel = spec.homeLabel
        } else {
            // Light mode swaps bg <-> fg using the chosen theme's bright LCD surface and deep ink
            baseBg = spec.fg
            baseFg = spec.ink
            baseDim = ColorMath.blend(spec.fg, spec.ink, 0.54f)
            baseFillBase = baseFg
            baseFillDot = ColorMath.blend(spec.ink, spec.fg, 0.16f)
            baseInk = baseBg
            baseHomeLabel = ColorMath.blend(spec.fg, spec.ink, 0.80f)
        }

        bg = ColorMath.transform(baseBg, isLight, tint, contrast)
        fg = ColorMath.transform(baseFg, isLight, tint, contrast)
        dim = ColorMath.transform(baseDim, isLight, tint, contrast)
        fillBase = ColorMath.transform(baseFillBase, isLight, tint, contrast)
        fillDot = ColorMath.transform(baseFillDot, isLight, tint, contrast)
        ink = ColorMath.transform(baseInk, isLight, tint, contrast)
        homeLabel = ColorMath.transform(baseHomeLabel, isLight, tint, contrast)

        pagerBg = ColorMath.transform(spec.pagerBg, false, tint, contrast)
        pagerFrame = ColorMath.transform(spec.pagerFrame, false, tint, contrast)
        pagerFrameBorder = ColorMath.transform(spec.pagerFrameBorder, false, tint, contrast)
        lcd = ColorMath.transform(spec.lcd, true, tint, contrast)
        lcdDot = ColorMath.transform(spec.lcdDot, true, tint, contrast)
        lcdInk = ColorMath.transform(spec.lcdInk, true, tint, contrast)
        pagerBtn = ColorMath.transform(spec.pagerBtn, false, tint, contrast)
        pagerBtnShadow = ColorMath.transform(spec.pagerBtnShadow, false, tint, contrast)
        pagerBtnDimText = ColorMath.transform(spec.pagerBtnDimText, false, tint, contrast)
        pagerLeaveText = ColorMath.transform(spec.pagerLeaveText, false, tint, contrast)

        rebuildShadersAndPaints()
        Icons.clearCache()
        HomeStyles.clearCache()
    }

    private fun rebuildShadersAndPaints() {
        // 6x6 tile with 2x2 dot (4/36 = 11.1% dots of fillDot on fillBase)
        val dt = ditherTile ?: Bitmap.createBitmap(6, 6, Bitmap.Config.ARGB_8888).also { ditherTile = it }
        for (y in 0 until 6) {
            for (x in 0 until 6) {
                val isDot = (x < 2 && y < 2)
                dt.setPixel(x, y, if (isDot) fillDot else fillBase)
            }
        }
        fillShader = BitmapShader(dt, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)

        // 4x4 subtle LCD matrix tile
        val lt = lcdTile ?: Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).also { lcdTile = it }
        val lcdCorner = ColorMath.blend(lcdDot, lcdInk, 0.08f)
        for (y in 0 until 4) {
            for (x in 0 until 4) {
                val c = when {
                    x == 0 && y == 0 -> lcdCorner
                    x == 0 || y == 0 -> lcdDot
                    else -> lcd
                }
                lt.setPixel(x, y, c)
            }
        }
        lcdShader = BitmapShader(lt, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)

        bgPaint.color = bg
        fgPaint.color = fg
        fgStrokePaint.color = fg
        fgStrokePaint.strokeWidth = borderPx
        dimPaint.color = dim
        fillPaint.shader = fillShader
        inkPaint.color = ink
        lcdPaint.shader = lcdShader
        lcdInkPaint.color = lcdInk
    }
}

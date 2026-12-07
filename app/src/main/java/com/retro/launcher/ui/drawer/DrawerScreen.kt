package com.retro.launcher.ui.drawer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Editable
import android.text.InputType
import android.text.TextPaint
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.OverScroller
import com.retro.launcher.core.BgExecutor
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.data.AppEntry
import com.retro.launcher.data.AppRepo
import com.retro.launcher.data.FileEntry
import com.retro.launcher.data.FileSearchFormat
import com.retro.launcher.data.FileSearchRepo
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Alphabetical app drawer ("Extras ▸") with right-edge # A..Z fast-scroll rail,
 * plus dedicated Search mode (launched from Home search bar).
 */
class DrawerScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    private val appRepo: AppRepo,
) : FrameLayout(context), Screen {

    enum class Mode { BROWSE, SEARCH }

    override val view: View get() = this

    private val headerView = HeaderView(context)
    private val listView = AppListCanvas(context)
    private val searchContainer = SearchBarView(context)

    private var mode: Mode = Mode.BROWSE
    private var topInset = 0
    private var bottomInset = 0
    private var apps: List<AppEntry> = emptyList()
    private var fileResults: List<FileEntry> = emptyList()
    private var query: String = ""
    private var fileSearchSeq = 0

    init {
        setWillNotDraw(false)
        addView(headerView)
        addView(listView)
        addView(searchContainer)
    }

    fun openBrowse() {
        mode = Mode.BROWSE
    }

    fun openSearch() {
        mode = Mode.SEARCH
    }

    override fun onShow() {
        translationY = 0f
        query = ""
        searchContainer.clearQuerySilently()
        val isSearchOnly = mode == Mode.SEARCH
        val showSearch = isSearchOnly || prefs.drawerSearchEnabled
        headerView.visibility = if (isSearchOnly) View.GONE else View.VISIBLE
        searchContainer.visibility = if (showSearch) View.VISIBLE else View.GONE
        refreshApps()
        if (isSearchOnly) {
            post { openKeyboard() }
        } else {
            closeKeyboard()
        }
        requestLayout()
    }

    override fun onHide() {
        translationY = 0f
        closeKeyboard()
    }

    override fun onBack(): Boolean {
        if (mode == Mode.SEARCH) {
            if (query.isNotEmpty()) {
                query = ""
                searchContainer.clearQuerySilently()
                refreshApps()
                return true
            }
            return false
        }
        if (searchContainer.visibility == View.VISIBLE && (query.isNotEmpty() || searchContainer.edit.hasFocus())) {
            query = ""
            searchContainer.clearQuerySilently()
            closeKeyboard()
            refreshApps()
            return true
        }
        return false
    }

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        requestLayout()
        invalidate()
    }

    override fun onThemeChanged() {
        searchContainer.applyTheme()
        headerView.invalidate()
        listView.invalidate()
        searchContainer.invalidate()
        invalidate()
    }

    fun refreshApps() {
        val total = appRepo.totalLaunchableCount()
        val filesActive = mode == Mode.SEARCH && prefs.searchFilesEnabled
        searchContainer.updateHint(total, filesActive)
        updateDisplayedApps()
    }

    private fun updateDisplayedApps() {
        val hasQuery = query.isNotBlank()
        if (mode == Mode.BROWSE) {
            fileSearchSeq++
            fileResults = emptyList()
            val activeQuery = if (searchContainer.visibility == View.VISIBLE) query else ""
            val searching = activeQuery.isNotBlank()
            apps = appRepo.drawerApps(activeQuery)
            listView.setItems(
                apps.map { SearchRow.App(it) },
                resetScroll = true,
                bottomAlign = searching,
                showEmptyPrompt = true,
                emptyLabel = "No matching apps",
            )
            return
        }

        apps = if (hasQuery) appRepo.drawerApps(query) else emptyList()
        val wantFiles = prefs.searchFilesEnabled && hasQuery
        if (!wantFiles) {
            fileSearchSeq++
            fileResults = emptyList()
            listView.setItems(
                apps.map { SearchRow.App(it) },
                resetScroll = true,
                bottomAlign = true,
                showEmptyPrompt = hasQuery,
                emptyLabel = "No matching apps",
            )
            return
        }

        if (!FileSearchRepo.hasAllFilesAccess()) {
            fileSearchSeq++
            fileResults = emptyList()
            val combined = ArrayList<SearchRow>(apps.size + 1)
            combined.add(
                SearchRow.Action("Allow all files access to search files") {
                    FileSearchRepo.openAllFilesAccessSettings(context)
                },
            )
            for (a in apps) combined.add(SearchRow.App(a))
            listView.setItems(
                combined,
                resetScroll = true,
                bottomAlign = true,
                showEmptyPrompt = false,
                emptyLabel = "No matching apps or files",
            )
            return
        }

        val combinedNow = apps.map { SearchRow.App(it) }
        listView.setItems(
            combinedNow,
            resetScroll = true,
            bottomAlign = true,
            showEmptyPrompt = hasQuery,
            emptyLabel = "Searching files...",
        )
        val seq = ++fileSearchSeq
        val qCopy = query.trim()
        val appCtx = context.applicationContext
        BgExecutor.execute {
            val foundFiles = FileSearchRepo.search(appCtx, qCopy, limit = 16)
            BgExecutor.postMain {
                if (seq != fileSearchSeq || mode != Mode.SEARCH || !prefs.searchFilesEnabled) return@postMain
                fileResults = foundFiles
                val merged = ArrayList<SearchRow>(foundFiles.size + apps.size)
                for (f in foundFiles.asReversed()) merged.add(SearchRow.File(f))
                for (a in apps) merged.add(SearchRow.App(a))
                listView.setItems(
                    merged,
                    resetScroll = true,
                    bottomAlign = true,
                    showEmptyPrompt = query.isNotBlank(),
                    emptyLabel = "No matching apps or files",
                )
            }
        }
    }

    private fun openKeyboard() {
        searchContainer.edit.requestFocus()
        searchContainer.edit.setSelection(searchContainer.edit.text?.length ?: 0)
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.showSoftInput(searchContainer.edit, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun closeKeyboard() {
        searchContainer.edit.clearFocus()
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(searchContainer.edit.windowToken, 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)

        val showHeader = headerView.visibility == View.VISIBLE
        val showSearch = searchContainer.visibility == View.VISIBLE
        val headerH = if (showHeader) topInset + Theme.snapInt(56f) else topInset
        val searchH = if (showSearch) Theme.snapInt(48f) else 0
        val botPad = if (showSearch) bottomInset + Theme.snapInt(12f) else bottomInset + Theme.snapInt(8f)
        val searchTop = (h - botPad - searchH).coerceAtLeast(headerH)
        val listBot = if (showSearch) searchTop - Theme.snapInt(6f) else (h - botPad).coerceAtLeast(headerH)
        val listH = (listBot - headerH).coerceAtLeast(0)

        headerView.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(headerH, MeasureSpec.EXACTLY),
        )
        listView.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(listH, MeasureSpec.EXACTLY),
        )
        searchContainer.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(searchH, MeasureSpec.EXACTLY),
        )
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val w = right - left
        val h = bottom - top
        val showHeader = headerView.visibility == View.VISIBLE
        val showSearch = searchContainer.visibility == View.VISIBLE
        val headerH = if (showHeader) topInset + Theme.snapInt(56f) else topInset
        val searchH = if (showSearch) Theme.snapInt(48f) else 0
        val botPad = if (showSearch) bottomInset + Theme.snapInt(12f) else bottomInset + Theme.snapInt(8f)
        val searchTop = (h - botPad - searchH).coerceAtLeast(headerH)
        val listBot = if (showSearch) searchTop - Theme.snapInt(6f) else (h - botPad).coerceAtLeast(headerH)

        if (showHeader) {
            headerView.layout(0, 0, w, headerH)
        } else {
            headerView.layout(0, 0, 0, 0)
        }
        listView.layout(0, headerH, w, listBot)
        if (showSearch) {
            searchContainer.layout(0, searchTop, w, searchTop + searchH)
        } else {
            searchContainer.layout(0, 0, 0, 0)
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Theme.bgPaint)
    }

    private inner class HeaderView(context: Context) : View(context) {
        private val textPaint = Paint()
        private val headerTouchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var headerDownX = 0f
        private var headerDownY = 0f
        private var pullingHome = false

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val margin = Theme.screenMarginH
            val rowTop = topInset.toFloat() + Theme.dp(10f)
            val rowH = Theme.dp(36f)
            val cy = rowTop + rowH * 0.5f

            Fonts.applyMono(textPaint, Theme.dp(16f), Theme.fg)
            val fm = textPaint.fontMetrics
            val base = cy - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText("Apps", margin, base, textPaint)

            val dotY = (height - Theme.dp(4f)).roundToInt().toFloat()
            DrawKit.drawDottedHLine(canvas, margin, w - margin, dotY, Theme.dottedStep, Theme.fgPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (mode != Mode.BROWSE) return super.onTouchEvent(event)
            val x = event.x
            val y = event.y
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    headerDownX = x
                    headerDownY = y
                    pullingHome = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = y - headerDownY
                    val dx = x - headerDownX
                    if (!pullingHome && listView.isAtTop() && dy > headerTouchSlop && abs(dy) > abs(dx)) {
                        pullingHome = true
                    }
                    if (pullingHome) {
                        this@DrawerScreen.translationY = (dy * 0.45f).coerceAtLeast(0f)
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    pullingHome = false
                    this@DrawerScreen.translationY = 0f
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val shouldPop = pullingHome && (y - headerDownY) >= Theme.dp(48f)
                    pullingHome = false
                    this@DrawerScreen.translationY = 0f
                    if (shouldPop) {
                        host.pop()
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private inner class SearchBarView(context: Context) : FrameLayout(context) {
        val edit: EditText = EditText(context)
        private val iconPaint = Paint()
        private var suppressTextWatcher = false

        init {
            setWillNotDraw(false)
            applyTheme()
            edit.apply {
                background = null
                isSingleLine = true
                setHorizontallyScrolling(true)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                includeFontPadding = false
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                imeOptions = EditorInfo.IME_ACTION_GO
                setPadding(0, 0, Theme.snapInt(12f), 0)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        if (suppressTextWatcher) return
                        query = s?.toString().orEmpty()
                        updateDisplayedApps()
                    }
                })
                setOnEditorActionListener { _, actionId, event ->
                    val isEnter = actionId == EditorInfo.IME_ACTION_GO ||
                        actionId == EditorInfo.IME_ACTION_SEARCH ||
                        actionId == EditorInfo.IME_ACTION_DONE ||
                        (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                    if (isEnter && apps.size == 1 && fileResults.isEmpty()) {
                        closeKeyboard()
                        host.launchApp(apps[0])
                        true
                    } else if (isEnter && apps.isEmpty() && fileResults.size == 1) {
                        closeKeyboard()
                        FileSearchRepo.openFile(context, fileResults[0])
                        true
                    } else {
                        false
                    }
                }
            }
            addView(edit, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }

        fun applyTheme() {
            edit.typeface = Fonts.plexMono
            edit.textSize = 14f
            edit.setTextColor(Theme.fg)
            edit.setHintTextColor(Theme.dim)
        }

        fun updateHint(totalCount: Int, includeFiles: Boolean = false) {
            edit.hint = if (includeFiles) "Search $totalCount apps & files" else "Search all $totalCount apps"
        }

        fun clearQuerySilently() {
            suppressTextWatcher = true
            edit.setText("")
            suppressTextWatcher = false
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = MeasureSpec.getSize(heightMeasureSpec)
            setMeasuredDimension(w, h)
            val margin = Theme.snapInt(20f)
            val iconArea = Theme.snapInt(38f)
            val ew = (w - margin * 2 - iconArea - Theme.snapInt(6f)).coerceAtLeast(10)
            val eh = (h - Theme.snapInt(8f)).coerceAtLeast(10)
            edit.measure(
                MeasureSpec.makeMeasureSpec(ew, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(eh, MeasureSpec.EXACTLY),
            )
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            val margin = Theme.snapInt(20f)
            val iconArea = Theme.snapInt(38f)
            edit.layout(margin + iconArea, Theme.snapInt(4f), (right - left) - margin - Theme.snapInt(6f), (bottom - top) - Theme.snapInt(4f))
        }

        override fun onDraw(canvas: Canvas) {
            val margin = Theme.screenMarginH
            val boxTop = 0f
            val boxBot = height.toFloat()
            DrawKit.drawCrispBorder(canvas, margin, boxTop, width - margin, boxBot, Theme.borderPx, Theme.fgStrokePaint)

            iconPaint.color = Theme.dim
            Fonts.drawMagnifier(
                canvas,
                margin + Theme.dp(20f),
                height * 0.5f,
                Theme.dp(6.5f),
                Theme.borderPx * 0.95f,
                iconPaint,
            )
        }
    }

    private sealed class SearchRow {
        class App(val entry: AppEntry) : SearchRow()
        class File(val entry: FileEntry) : SearchRow()
        class Action(val label: String, val onTap: () -> Unit) : SearchRow()
    }

    private inner class AppListCanvas(context: Context) : View(context) {
        private val railLetters = Array(27) { idx -> if (idx == 0) "#" else ('A' + idx - 1).toString() }
        private val scroller = OverScroller(context)
        private val textPaint = TextPaint()
        private val railPaint = Paint()
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val minFlingVel = ViewConfiguration.get(context).scaledMinimumFlingVelocity
        private val maxFlingVel = ViewConfiguration.get(context).scaledMaximumFlingVelocity

        private var items: List<SearchRow> = emptyList()
        private var bottomAlign = false
        private var pinToBottom = false
        private var showEmptyPrompt = true
        private var emptyLabel = "No matching apps"
        private var scrollYPos = 0f
        private var velocityTracker: VelocityTracker? = null
        private var draggingList = false
        private var pullingToClose = false
        private var downAtTop = false
        private var suppressTap = false
        private var draggingRail = false
        private var activeRailIdx = -1
        private var railFingerY = -1f
        private var displayFingerY = -1f
        private var railBulgeProgress = 0f
        private var targetRailScrollY = -1f
        private var downX = 0f
        private var downY = 0f
        private var lastY = 0f
        private var downRowIdx = -1
        private var longPressFired = false

        private val longPressRunnable = Runnable {
            val idx = downRowIdx
            val row = items.getOrNull(idx) as? SearchRow.App
            if (row != null && !draggingList && !draggingRail && !pullingToClose) {
                longPressFired = true
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showAppMenu(row.entry)
            }
        }

        private val bubbleRect = RectF()
        private val bubbleShadow = Paint()

        private fun railBounds(viewH: Float): Pair<Float, Float> {
            val botLift = max(Theme.dp(62f), viewH * 0.11f)
            val bot = (viewH - botLift).coerceAtLeast(Theme.dp(80f))
            val maxAvail = (bot - Theme.dp(12f)).coerceAtLeast(Theme.dp(60f))
            val railH = max(viewH * 0.46f, Theme.dp(230f)).coerceAtMost(maxAvail)
            val top = (bot - railH).coerceAtLeast(Theme.dp(12f))
            return top to bot
        }

        fun isAtTop(): Boolean = scrollYPos <= 0.5f && scroller.isFinished

        fun setItems(
            list: List<SearchRow>,
            resetScroll: Boolean,
            bottomAlign: Boolean = false,
            showEmptyPrompt: Boolean = true,
            emptyLabel: String = "No matching apps",
        ) {
            items = list
            this.bottomAlign = bottomAlign
            this.showEmptyPrompt = showEmptyPrompt
            this.emptyLabel = emptyLabel
            if (resetScroll) {
                scroller.abortAnimation()
                pinToBottom = bottomAlign
                scrollYPos = if (bottomAlign) maxScroll() else 0f
            } else {
                pinToBottom = false
                scrollYPos = scrollYPos.coerceIn(0f, maxScroll())
            }
            invalidate()
        }

        private fun rowH(): Float = Theme.dp(48f)

        private fun contentTopOffset(): Float =
            if (bottomAlign && items.isNotEmpty()) max(0f, height.toFloat() - items.size * rowH()) else 0f

        private fun maxScroll(): Float = max(0f, items.size * rowH() - height.toFloat())

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            scrollYPos = if (pinToBottom && bottomAlign) maxScroll() else scrollYPos.coerceIn(0f, maxScroll())
        }

        override fun computeScroll() {
            if (scroller.computeScrollOffset()) {
                scrollYPos = scroller.currY.toFloat().coerceIn(0f, maxScroll())
                postInvalidateOnAnimation()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val margin = Theme.screenMarginH
            val railW = if (bottomAlign) 0f else Theme.dp(34f)
            val maxTextW = w - margin - railW - Theme.dp(8f)
            val rh = rowH()
            val topOffset = contentTopOffset()

            if (items.isEmpty()) {
                if (showEmptyPrompt) {
                    Fonts.applyMono(textPaint, Theme.drawerRowTextPx, Theme.dim)
                    val emptyY = if (bottomAlign) (h - Theme.dp(20f)) else Theme.dp(36f)
                    canvas.drawText(emptyLabel, margin, emptyY, textPaint)
                }
            } else {
                val first = ((scrollYPos - topOffset) / rh).toInt().coerceAtLeast(0)
                val last = min(items.lastIndex, ((scrollYPos - topOffset + h) / rh).toInt() + 1)
                for (i in first..last) {
                    val top = topOffset + i * rh - scrollYPos
                    val cy = top + rh * 0.5f
                    when (val row = items[i]) {
                        is SearchRow.App -> {
                            if (i > 0 && items[i - 1] is SearchRow.File) {
                                DrawKit.drawDottedHLine(canvas, margin, w - margin, top + Theme.dp(1f), Theme.dottedStep, Theme.dimPaint)
                            }
                            Fonts.applyMono(textPaint, Theme.drawerRowTextPx, Theme.fg)
                            val fm = textPaint.fontMetrics
                            val base = cy - (fm.ascent + fm.descent) * 0.5f
                            val name = TextUtils.ellipsize(row.entry.displayLabel, textPaint, maxTextW, TextUtils.TruncateAt.END).toString()
                            canvas.drawText(name, margin, base, textPaint)
                        }
                        is SearchRow.File -> {
                            val f = row.entry
                            // Inverted retro extension tag [PDF] / [IMG] / [FILE]
                            val tagW = Theme.dp(36f)
                            val tagH = Theme.dp(18f)
                            val tagTop = cy - tagH * 0.5f
                            canvas.drawRect(margin, tagTop, margin + tagW, tagTop + tagH, Theme.fillPaint)
                            Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.ink, 0.06f)
                            textPaint.textAlign = Paint.Align.CENTER
                            val tfm = textPaint.fontMetrics
                            Fonts.drawPixelText(canvas, f.extTag, margin + tagW * 0.5f, cy - (tfm.ascent + tfm.descent) * 0.5f, textPaint)
                            textPaint.textAlign = Paint.Align.LEFT

                            // Right-aligned folder & size metadata
                            val metaText = "${f.folder} · ${FileSearchFormat.formatSize(f.sizeBytes)}"
                            Fonts.applyMono(textPaint, Theme.dp(10.5f), Theme.dim)
                            val metaW = min(textPaint.measureText(metaText), (w - margin * 2f) * 0.36f)
                            val ellMeta = TextUtils.ellipsize(metaText, textPaint, metaW, TextUtils.TruncateAt.END).toString()
                            textPaint.textAlign = Paint.Align.RIGHT
                            val mfm = textPaint.fontMetrics
                            canvas.drawText(ellMeta, w - margin, cy - (mfm.ascent + mfm.descent) * 0.5f, textPaint)
                            textPaint.textAlign = Paint.Align.LEFT

                            // File display name
                            val nameLeft = margin + tagW + Theme.dp(10f)
                            val nameMaxW = (w - margin - metaW - Theme.dp(10f) - nameLeft).coerceAtLeast(Theme.dp(40f))
                            Fonts.applyMono(textPaint, Theme.drawerRowTextPx * 0.92f, Theme.fg)
                            val nfm = textPaint.fontMetrics
                            val ellName = TextUtils.ellipsize(f.name, textPaint, nameMaxW, TextUtils.TruncateAt.MIDDLE).toString()
                            canvas.drawText(ellName, nameLeft, cy - (nfm.ascent + nfm.descent) * 0.5f, textPaint)
                        }
                        is SearchRow.Action -> {
                            DrawKit.drawCrispBorder(canvas, margin, top + Theme.dp(6f), w - margin, top + rh - Theme.dp(6f), Theme.borderPx, Theme.fgStrokePaint)
                            Fonts.applyMono(textPaint, Theme.dp(12f), Theme.fg)
                            textPaint.textAlign = Paint.Align.CENTER
                            val afm = textPaint.fontMetrics
                            canvas.drawText(row.label, w * 0.5f, cy - (afm.ascent + afm.descent) * 0.5f, textPaint)
                            textPaint.textAlign = Paint.Align.LEFT
                        }
                    }
                }
            }

            if (!bottomAlign) {
                // Step smooth record-selector bulge, continuous finger Y, and eased list scroll
                var needAnimFrame = false
                if (draggingRail) {
                    if (railBulgeProgress < 1f) {
                        railBulgeProgress = min(1f, railBulgeProgress + 0.22f)
                        if (railBulgeProgress < 1f) needAnimFrame = true
                    }
                    if (railFingerY >= 0f) {
                        if (displayFingerY < 0f) displayFingerY = railFingerY
                        val dyf = railFingerY - displayFingerY
                        if (abs(dyf) > 0.6f) {
                            displayFingerY += dyf * 0.42f
                            needAnimFrame = true
                        } else {
                            displayFingerY = railFingerY
                        }
                    }
                } else if (railBulgeProgress > 0f) {
                    railBulgeProgress = max(0f, railBulgeProgress - 0.14f)
                    if (railBulgeProgress > 0f) {
                        needAnimFrame = true
                    } else {
                        activeRailIdx = -1
                        displayFingerY = -1f
                        railFingerY = -1f
                    }
                }
                if (targetRailScrollY >= 0f) {
                    val ds = targetRailScrollY - scrollYPos
                    if (abs(ds) > 0.8f) {
                        scrollYPos = (scrollYPos + ds * 0.42f).coerceIn(0f, maxScroll())
                        needAnimFrame = true
                    } else {
                        scrollYPos = targetRailScrollY.coerceIn(0f, maxScroll())
                        if (!draggingRail) targetRailScrollY = -1f
                    }
                }

                // Bottom-half record-selector rack (#, A..Z) with raised-cosine wave bulge
                val rightEdge = w - Theme.dp(6f)
                val railCx = w - Theme.dp(18f)
                val (railTop, railBot) = railBounds(h)
                val stepH = (railBot - railTop) / railLetters.size
                val baseRailSize = min(Theme.drawerRailTextPx, stepH * 0.85f).coerceAtLeast(Theme.dp(7f))
                val floatIdx = if (displayFingerY >= 0f && stepH > 0f) {
                    ((displayFingerY - railTop) / stepH - 0.5f).coerceIn(0f, railLetters.lastIndex.toFloat())
                } else {
                    activeRailIdx.toFloat()
                }
                val maxBulgePx = Theme.dp(34f) * railBulgeProgress

                for (i in railLetters.indices) {
                    val wave = if (railBulgeProgress > 0f && floatIdx >= 0f) {
                        DrawerIndexMath.raisedCosineBulge(abs(i - floatIdx), radius = 4.6f)
                    } else {
                        0f
                    }
                    val activeWave = wave * railBulgeProgress
                    val cx = railCx - maxBulgePx * wave
                    val size = baseRailSize * (1f + 0.65f * activeWave)
                    val color = if (i == activeRailIdx || activeWave > 0.35f) Theme.fg else Theme.dim

                    // Mechanical selector tick mark on the right rack edge
                    val tickLen = Theme.dp(3f) + Theme.dp(9f) * activeWave
                    val cy = railTop + (i + 0.5f) * stepH
                    bubbleShadow.style = Paint.Style.FILL
                    bubbleShadow.color = if (i == activeRailIdx && railBulgeProgress > 0.2f) Theme.fg else Theme.dim
                    val tickThick = if (i == activeRailIdx && railBulgeProgress > 0.2f) Theme.dp(1.6f) else Theme.dp(1f)
                    canvas.drawRect(rightEdge - tickLen, cy - tickThick * 0.5f, rightEdge, cy + tickThick * 0.5f, bubbleShadow)

                    Fonts.applyPixel(railPaint, size, color)
                    railPaint.textAlign = Paint.Align.CENTER
                    val fm = railPaint.fontMetrics
                    val base = cy - (fm.ascent + fm.descent) * 0.5f
                    Fonts.drawPixelText(canvas, railLetters[i], cx, base, railPaint)
                }
                railPaint.textAlign = Paint.Align.LEFT

                // Record-selector mechanical flip plate & pointer needle when held/sliding
                if (railBulgeProgress > 0.05f && activeRailIdx in railLetters.indices && floatIdx >= 0f) {
                    val activeCy = railTop + (floatIdx + 0.5f) * stepH
                    val apexX = railCx - maxBulgePx
                    val boxW = Theme.dp(46f)
                    val boxH = Theme.dp(44f)
                    val boxRight = apexX - Theme.dp(18f)
                    val boxTop = (activeCy - boxH * 0.5f).coerceIn(Theme.dp(8f), h - boxH - Theme.dp(8f))
                    bubbleRect.set(boxRight - boxW, boxTop, boxRight, boxTop + boxH)

                    // Horizontal selector needle linking the active notch on the rack to the card
                    val needleY = bubbleRect.centerY()
                    bubbleShadow.style = Paint.Style.STROKE
                    bubbleShadow.strokeWidth = Theme.borderPx
                    bubbleShadow.color = Theme.fg
                    canvas.drawLine(bubbleRect.right, needleY, apexX - Theme.dp(9f), needleY, bubbleShadow)

                    val shadowOff = Theme.dp(2.5f)
                    bubbleShadow.style = Paint.Style.FILL
                    bubbleShadow.color = Theme.fg
                    canvas.drawRect(
                        bubbleRect.left + shadowOff,
                        bubbleRect.top + shadowOff,
                        bubbleRect.right + shadowOff,
                        bubbleRect.bottom + shadowOff,
                        bubbleShadow,
                    )
                    bubbleShadow.color = Theme.bg
                    canvas.drawRect(bubbleRect, bubbleShadow)
                    DrawKit.drawCrispBorder(canvas, bubbleRect.left, bubbleRect.top, bubbleRect.right, bubbleRect.bottom, Theme.borderPx, Theme.fgStrokePaint)

                    // Subtle record-selector mechanical split groove & pin marks on card edges
                    bubbleShadow.color = Theme.dim
                    val grooveThick = Theme.dp(1f)
                    canvas.drawRect(bubbleRect.left + Theme.dp(4f), needleY - grooveThick * 0.5f, bubbleRect.left + Theme.dp(8f), needleY + grooveThick * 0.5f, bubbleShadow)
                    canvas.drawRect(bubbleRect.right - Theme.dp(8f), needleY - grooveThick * 0.5f, bubbleRect.right - Theme.dp(4f), needleY + grooveThick * 0.5f, bubbleShadow)

                    Fonts.applyPixel(railPaint, Theme.dp(21f), Theme.fg)
                    railPaint.textAlign = Paint.Align.CENTER
                    val bfm = railPaint.fontMetrics
                    Fonts.drawPixelText(
                        canvas,
                        railLetters[activeRailIdx],
                        bubbleRect.centerX(),
                        bubbleRect.centerY() - (bfm.ascent + bfm.descent) * 0.5f,
                        railPaint,
                    )
                    railPaint.textAlign = Paint.Align.LEFT
                }

                if (needAnimFrame) {
                    postInvalidateOnAnimation()
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val x = event.x
            val y = event.y
            val railZoneLeft = width - Theme.dp(42f)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val wasFlinging = !scroller.isFinished
                    scroller.abortAnimation()
                    downX = x
                    downY = y
                    lastY = y
                    longPressFired = false
                    draggingList = false
                    pullingToClose = false
                    downAtTop = !wasFlinging && scrollYPos <= 0.5f
                    suppressTap = wasFlinging
                    val (railTop, railBot) = railBounds(height.toFloat())
                    val inRailY = y >= railTop - Theme.dp(8f) && y <= railBot + Theme.dp(8f)
                    if (!bottomAlign && x >= railZoneLeft && inRailY) {
                        draggingRail = true
                        downRowIdx = -1
                        targetRailScrollY = scrollYPos
                        displayFingerY = y
                        jumpToRailY(y)
                    } else {
                        targetRailScrollY = -1f
                        draggingRail = false
                        velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                        val relY = y + scrollYPos - contentTopOffset()
                        val idx = if (relY >= 0f) (relY / rowH()).toInt() else -1
                        downRowIdx = if (idx in items.indices) idx else -1
                        if (!suppressTap && downRowIdx >= 0) {
                            postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                        }
                    }
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (draggingRail) {
                        jumpToRailY(y)
                        return true
                    }
                    velocityTracker?.addMovement(event)
                    val dxDown = x - downX
                    val dyDown = y - downY
                    if (!suppressTap && (abs(dxDown) > touchSlop || abs(dyDown) > touchSlop)) {
                        suppressTap = true
                        removeCallbacks(longPressRunnable)
                    }
                    if (!draggingList && !pullingToClose) {
                        if (downAtTop && dyDown > touchSlop && abs(dyDown) > abs(dxDown)) {
                            pullingToClose = true
                            removeCallbacks(longPressRunnable)
                        } else if (abs(dyDown) > touchSlop) {
                            draggingList = true
                            removeCallbacks(longPressRunnable)
                        }
                    }
                    if (pullingToClose) {
                        this@DrawerScreen.translationY = (dyDown * 0.45f).coerceAtLeast(0f)
                        return true
                    }
                    if (draggingList) {
                        pinToBottom = false
                        val dy = lastY - y
                        scrollYPos = (scrollYPos + dy).coerceIn(0f, maxScroll())
                        lastY = y
                        invalidate()
                    }
                    return true
                }

                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(longPressRunnable)
                    recycleTracker()
                    draggingList = false
                    pullingToClose = false
                    this@DrawerScreen.translationY = 0f
                    suppressTap = false
                    draggingRail = false
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_UP -> {
                    removeCallbacks(longPressRunnable)
                    if (draggingRail) {
                        draggingRail = false
                        suppressTap = false
                        invalidate()
                        return true
                    }
                    if (pullingToClose) {
                        val dyTotal = y - downY
                        var vyDown = 0f
                        velocityTracker?.let { vt ->
                            vt.computeCurrentVelocity(1000, maxFlingVel.toFloat())
                            vyDown = vt.yVelocity
                        }
                        recycleTracker()
                        pullingToClose = false
                        suppressTap = false
                        this@DrawerScreen.translationY = 0f
                        if (dyTotal >= Theme.dp(48f) || (dyTotal >= Theme.dp(20f) && vyDown > minFlingVel)) {
                            closeKeyboard()
                            host.pop()
                        }
                        return true
                    }
                    if (draggingList) {
                        velocityTracker?.let { vt ->
                            vt.computeCurrentVelocity(1000, maxFlingVel.toFloat())
                            val vy = -vt.yVelocity.toInt()
                            if (abs(vy) > minFlingVel) {
                                scroller.fling(
                                    0,
                                    scrollYPos.roundToInt(),
                                    0,
                                    vy,
                                    0,
                                    0,
                                    0,
                                    maxScroll().roundToInt(),
                                )
                                postInvalidateOnAnimation()
                            }
                        }
                        recycleTracker()
                        draggingList = false
                        suppressTap = false
                        return true
                    }
                    recycleTracker()
                    val canTap = !suppressTap && !longPressFired
                    suppressTap = false
                    if (canTap && abs(x - downX) <= touchSlop && abs(y - downY) <= touchSlop) {
                        when (val tapped = items.getOrNull(downRowIdx)) {
                            is SearchRow.App -> {
                                closeKeyboard()
                                host.launchApp(tapped.entry)
                            }
                            is SearchRow.File -> {
                                closeKeyboard()
                                FileSearchRepo.openFile(context, tapped.entry)
                            }
                            is SearchRow.Action -> {
                                closeKeyboard()
                                tapped.onTap()
                            }
                            null -> if (mode == Mode.SEARCH && query.isBlank()) {
                                closeKeyboard()
                                host.pop()
                            }
                        }
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun jumpToRailY(y: Float) {
            val (railTop, railBot) = railBounds(height.toFloat())
            val stepH = (railBot - railTop) / railLetters.size
            if (stepH <= 0f) return
            railFingerY = y.coerceIn(railTop, railBot)
            val idx = ((railFingerY - railTop) / stepH).toInt().coerceIn(0, railLetters.lastIndex)
            if (idx != activeRailIdx) {
                activeRailIdx = idx
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                val ch = railLetters[idx][0]
                val targetRow = DrawerIndexMath.targetRowForLetter(
                    ch,
                    items.map { (it as? SearchRow.App)?.entry?.displayLabel.orEmpty() },
                )
                targetRailScrollY = (targetRow * rowH()).coerceIn(0f, maxScroll())
            }
            invalidate()
        }

        private fun recycleTracker() {
            velocityTracker?.recycle()
            velocityTracker = null
        }

        private fun showAppMenu(app: AppEntry) {
            val isHidden = appRepo.isHidden(app.key)
            val actions = listOf(
                "Open" to { host.launchApp(app) },
                (if (isHidden) "Unhide from list" else "Hide from list") to {
                    appRepo.setHidden(app.key, !isHidden)
                    refreshApps()
                },
                "Rename" to {
                    host.showInputOverlay(
                        title = "Rename ${app.rawLabel}",
                        hint = app.rawLabel,
                        initial = appRepo.customName(app.key) ?: "",
                        numericOnly = false,
                        allowEmpty = true,
                    ) { nextName ->
                        appRepo.setRenamed(app.key, nextName)
                        refreshApps()
                    }
                },
                "App info" to { host.openAppInfo(app) },
            )
            host.showActionOverlay(app.displayLabel, actions)
        }
    }
}

/** Pure letter-index & smooth bulge curve math used by AppListCanvas fast-scroll rail. */
object DrawerIndexMath {
    fun targetRowForLetter(ch: Char, labels: List<String>): Int {
        if (labels.isEmpty() || ch == '#') return 0
        val exact = labels.indexOfFirst { label ->
            val first = label.trim().firstOrNull()?.uppercaseChar() ?: '#'
            first >= ch
        }
        return if (exact >= 0) exact else labels.lastIndex
    }

    /** Smooth C1 raised-cosine wave in [0, 1] peaking at distance 0 and tapering to 0 at radius. */
    fun raisedCosineBulge(distance: Float, radius: Float = 4.6f): Float {
        if (radius <= 0f || distance >= radius) return 0f
        if (distance <= 0f) return 1f
        val t = (radius - distance) / radius
        return (0.5f - 0.5f * cos(t * Math.PI)).toFloat()
    }
}

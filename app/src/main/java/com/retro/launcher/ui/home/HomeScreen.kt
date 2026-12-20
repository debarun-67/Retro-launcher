package com.retro.launcher.ui.home

import com.retro.launcher.core.PersonalWallpaper
import com.retro.launcher.core.HandCommands
import com.retro.launcher.data.HandCamera
import android.content.Context
import com.retro.launcher.ui.appendSamples
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import com.retro.launcher.core.BgExecutor
import com.retro.launcher.core.DrawGestureRecognizer
import com.retro.launcher.core.FolderLogoStyle
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.HomeDesign
import com.retro.launcher.core.HomeStyles
import com.retro.launcher.core.Icons
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.core.WidgetPlacement
import com.retro.launcher.data.AppEntry
import com.retro.launcher.data.AppFolder
import com.retro.launcher.data.AppFolders
import com.retro.launcher.data.AppRepo
import com.retro.launcher.data.HealthData
import com.retro.launcher.data.MediaState
import com.retro.launcher.data.ScreenTime
import com.retro.launcher.data.StatusInfo
import com.retro.launcher.data.Steps
import com.retro.launcher.data.Weather
import com.retro.launcher.data.WeatherFormat
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Monochrome Canvas-drawn Home screen supporting:
 * - Multiple swipeable Home tabs with unlockable drag-and-drop Tab/Widget/App arranging that auto-saves & auto-relocks
 * - Customizable retro widgets & Dynamic Island media pill
 * - Non-blocking async-prewarmed Category Folders library (2/3 cols, faded logos/pixel/text, custom names & folders)
 */
class HomeScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    private val appRepo: AppRepo,
    private val weather: Weather,
    private val steps: Steps,
    private val healthData: HealthData,
    private val screenTime: ScreenTime,
    private val statusInfo: StatusInfo,
    private val mediaState: MediaState,
    private val onOpenSettings: () -> Unit,
    private val onOpenDrawer: () -> Unit,
    private val onOpenSearch: () -> Unit,
    private val onOpenEssentials: (Int) -> Unit,
    private val onOpenWidgetsSettings: () -> Unit,
) : View(context), Screen {

    override val view: View get() = this

    private enum class DragAxis { NONE, HORIZ_PAGE, VERT, DRAG_TAB, DRAG_APP, DRAG_WIDGET, DRAW_STROKE }

    private class FolderQuadHit(val rect: RectF, val app: AppEntry?, val folder: AppFolder)
    private class PageAppHit(val rect: RectF, val app: AppEntry)
    private class EmptyActionHit(val rect: RectF, val action: () -> Unit)

    private val cells: List<InfoCell> = InfoCellRegistry.buildDefault(prefs, steps, healthData, screenTime)
    private val textPaint = TextPaint()
    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val subtlePaint = Paint()
    private val bitmapPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val fadedBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val widgetsRenderer = HomeWidgetsRenderer(
        media = mediaState,
        openMedia = ::openExpandedMedia,
        context = context,
        host = host,
        prefs = prefs,
        weather = weather,
        steps = steps,
        healthData = healthData,
        screenTime = screenTime,
        statusInfo = statusInfo,
        onRequestInvalidate = { invalidate() },
    )

    private var topInset = 0
    private var bottomInset = 0
    private var dateStr: String = ""
    private var tempStr: String = ""
    @Volatile private var folderGeneration = 0
    private var folders: List<AppFolder> = emptyList()
    private var totalDrawerAppsCount: Int = 0
    private var activeWidgets: List<WidgetPlacement> = emptyList()

    private val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val coverClip = Path()
    private val coverRect = RectF()

    private val islandTriPath = Path()

    // Paging state
    private var currentPage = 0
    private var pageScrollX = 0f
    private val pageScrollY = FloatArray(6)
    private val pageMaxScrollY = FloatArray(6)
    private val pageScroller = OverScroller(context)
    private val vertScroller = OverScroller(context)

    // Unlock / Home edit state
    private var layoutUnlocked = false
    private fun isEditActive(): Boolean = layoutUnlocked || prefs.homeEditEnabled

    private val autoRelockRunnable = Runnable {
        if (layoutUnlocked && !prefs.homeEditEnabled) {
            layoutUnlocked = false
            draggingTabIdx = -1
            draggingAppIdx = -1
            draggingWidgetId = null
            invalidate()
        }
    }
    private val idleRelockRunnable = Runnable {
        if (layoutUnlocked && !prefs.homeEditEnabled && dragAxis == DragAxis.NONE) {
            layoutUnlocked = false
            invalidate()
        }
    }

    // Draggable tab strip chips (shown only when edit is active && multiPageEnabled)
    private val tabChipRects = ArrayList<RectF>()
    private var draggingTabIdx = -1
    private var dragTabCurX = 0f

    // Draggable app / widget inside active unlocked / edit page
    private var draggingAppIdx = -1
    private var dragItemCurX = 0f
    private var dragItemCurY = 0f
    private var draggingWidgetId: String? = null
    private val dragRect = RectF()
    private val widgetOrigin = RectF()
    private var dragWidgetOffX = 0f
    private var dragWidgetOffY = 0f

    // Hit targets
    private val mediaIslandRect = RectF()
    private val settingsRect = RectF()
    private val tempRect = RectF()
    private val infoCellRects = ArrayList<RectF>()
    private val hintRect = RectF()
    private val defaultBannerRect = RectF()
    private val searchRect = RectF()
    private val handRect = RectF()
    private var hands: HandCamera? = null
    private var handPrompt = "PALM"
    private var pendingHandStart = false
    private var homeVisible = false
    private var handTap = false
    private val handTimeout = Runnable { stopHands() }

    fun stopHands() {
        pendingHandStart = false
        removeCallbacks(handTimeout)
        hands?.close()
        hands = null
        handPrompt = "PALM"
        invalidate()
    }

    fun onCameraGranted() {
        pendingHandStart = true
        startHandsIfVisible()
    }

    private fun startHandsIfVisible() {
        if (!pendingHandStart || !homeVisible || !hasWindowFocus() || !prefs.handButtonEnabled) return
        pendingHandStart = false
        if (hands != null) return
        val rotation = (display?.rotation ?: 0) * 90
        val camera = HandCamera(context, rotation, prefs.handBindings, prefs.qrPaymentsOnly,
            prefs.qrApp, onResult = { prompt, action, appKey, payment ->
            handPrompt = prompt
            invalidate()
            if (action != null && homeVisible && hasWindowFocus() && !isEditActive() &&
                dragAxis == DragAxis.NONE && drawStrokes.isEmpty() && velocityTracker == null) {
                removeCallbacks(handTimeout)
                postDelayed(handTimeout, HandCommands.IDLE_MS)
                when (action) {
                    HandCommands.Action.NEXT -> snapToPage(currentPage + 1)
                    HandCommands.Action.PREVIOUS -> snapToPage(currentPage - 1)
                    HandCommands.Action.APPS -> if (prefs.appDrawerEnabled) onOpenDrawer() else snapToPage(foldersPageIdx())
                    HandCommands.Action.SEARCH -> onOpenSearch()
                    HandCommands.Action.HOME -> snapToPage(0)
                    HandCommands.Action.SETTINGS -> onOpenSettings()
                    HandCommands.Action.INSIGHTS -> host.openInsights()
                    HandCommands.Action.STOP -> stopHands()
                    HandCommands.Action.APP -> {
                        stopHands()
                        val target = appRepo.findByKey(appKey)
                        if (target != null && payment != null) openUpi(target, payment)
                        else if (target != null) host.launchApp(target)
                        else android.widget.Toast.makeText(context, "Choose an installed app in Hand gestures", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }, onError = { message ->
            stopHands()
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
        })
        hands = camera
        camera.start()
        postDelayed(handTimeout, HandCommands.IDLE_MS)
        invalidate()
    }

    private fun openUpi(target: AppEntry, payment: String) {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(payment))
            .setPackage(target.packageName)
        val opened = if (target.user != android.os.Process.myUserHandle()) false else try {
            context.startActivity(intent)
            true
        } catch (_: android.content.ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (!opened) android.widget.Toast.makeText(context,
            "Choose a UPI app in this profile under Hand gestures", android.widget.Toast.LENGTH_LONG).show()
    }

    private fun toggleHands() {
        if (hands != null) return stopHands()
        if (!prefs.handButtonEnabled) return
        if (isEditActive()) {
            android.widget.Toast.makeText(context, "Finish editing Home first", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (context.checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            host.requestHandCamera()
        } else onCameraGranted()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) startHandsIfVisible() else stopHands()
    }

    override fun onDetachedFromWindow() {
        stopHands()
        super.onDetachedFromWindow()
    }

    private val lockPillRect = RectF()
    private val unlockBannerRect = RectF()

    private val activeAppHits = ArrayList<PageAppHit>()
    private val activeWidgetHits = ArrayList<HomeWidgetsRenderer.PlacedHit>()
    private val activeFolderQuadHits = ArrayList<FolderQuadHit>()
    private val activeFolderExpandHits = ArrayList<Pair<RectF, AppFolder>>()
    private val activeFolderCardHits = ArrayList<Pair<RectF, AppFolder>>()
    private val activeEmptyHits = ArrayList<EmptyActionHit>()
    private val activeDrawBoardRect = RectF()
    private val activeWidgetRects = ArrayList<RectF>()

    private var downInEmptyDrawPad = false
    private val drawStrokes = ArrayList<ArrayList<DrawGestureRecognizer.StrokePt>>()
    private val drawTrailPath = Path()
    private val drawTrailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.SQUARE
        strokeJoin = Paint.Join.MITER
    }
    private var drawToastText: String? = null
    private val pendingDrawFinalizeRunnable = Runnable { finalizeDrawStrokes() }
    private val clearDrawToastRunnable = Runnable {
        drawToastText = null
        invalidate()
    }

    private var pageClipBottomY = 0f

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVel = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVel = ViewConfiguration.get(context).scaledMaximumFlingVelocity

    private var velocityTracker: VelocityTracker? = null
    private var dragAxis = DragAxis.NONE
    private var suppressTap = false
    private var downPage = 0
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var downAtVertTop = false
    private var downAppIndex = -1
    private var downInfoCellIndex = -1
    private var downWidgetIndex = -1
    private var downFolder: AppFolder? = null
    private var longPressFired = false

    private val longPressRunnable = Runnable {
        if (currentPage == foldersPageIdx()) {
            val f = downFolder
            if (f != null) {
                longPressFired = true
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showFolderActionsMenu(f)
            }
            return@Runnable
        }
        if (downAppIndex >= 0 && !isEditActive()) {
            longPressFired = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onOpenEssentials(currentPage.coerceAtMost(homeTabCount() - 1))
        } else if (downInfoCellIndex in cells.indices && currentPage == 0) {
            if (cells[downInfoCellIndex].onLongPress(host)) {
                longPressFired = true
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        } else if (downWidgetIndex in activeWidgetHits.indices) {
            if (widgetsRenderer.onWidgetLongPress(activeWidgetHits[downWidgetIndex].widget)) {
                longPressFired = true
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        }
    }

    private fun homeTabCount(): Int = if (prefs.multiPageEnabled) prefs.homePageCount else 1
    private fun hasFoldersPage(): Boolean = !prefs.appDrawerEnabled
    private fun totalPageCount(): Int = homeTabCount() + if (hasFoldersPage()) 1 else 0
    private fun foldersPageIdx(): Int = if (hasFoldersPage()) homeTabCount() else -1

    fun enterUnlockedArrangeMode() {
        layoutUnlocked = true
        scheduleIdleRelock()
        invalidate()
    }

    private fun scheduleIdleRelock() {
        removeCallbacks(autoRelockRunnable)
        removeCallbacks(idleRelockRunnable)
        if (!prefs.homeEditEnabled) {
            postDelayed(idleRelockRunnable, 12_000L)
        }
    }

    private fun scheduleDropAutoRelock() {
        removeCallbacks(idleRelockRunnable)
        removeCallbacks(autoRelockRunnable)
        if (!prefs.homeEditEnabled) {
            postDelayed(autoRelockRunnable, 550L)
        }
    }

    override fun onShow() {
        homeVisible = true
        startHandsIfVisible()
        refreshData()
    }

    override fun onHide() {
        homeVisible = false
        stopHands()
        clearLongPress()
        removeCallbacks(autoRelockRunnable)
        removeCallbacks(idleRelockRunnable)
        removeCallbacks(pendingDrawFinalizeRunnable)
        removeCallbacks(clearDrawToastRunnable)
        drawStrokes.clear()
        drawToastText = null
        layoutUnlocked = false
        draggingTabIdx = -1
        draggingAppIdx = -1
        draggingWidgetId = null
    }

    override fun onBack(): Boolean {
        if (isEditActive()) {
            layoutUnlocked = false
            prefs.homeEditEnabled = false
            removeCallbacks(autoRelockRunnable)
            removeCallbacks(idleRelockRunnable)
            invalidate()
            return true
        }
        // Back stays on the current home page, including the side panel.
        return true
    }

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        invalidate()
    }

    override fun onTimeTick() {
        bindTimeAndCells()
        invalidate()
    }

    override fun onThemeChanged() {
        MonochromeLogos.clearIfThemeChanged()
        prewarmVisibleFolders()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            pageScrollX = (currentPage * w).toFloat()
            prewarmVisibleFolders()
        }
    }

    fun drawWidgetPreview(canvas: Canvas, widget: WidgetPlacement, rect: RectF, nowMillis: Long) {
        widgetsRenderer.drawPreviewWidget(canvas, widget, rect, nowMillis)
    }

    fun refreshData() {
        statusInfo.refreshBatterySticky()
        activeWidgets = prefs.widgetPlacements
        val drawerVisible = appRepo.drawerApps("")
        totalDrawerAppsCount = appRepo.totalLaunchableCount()

        val tot = totalPageCount()
        if (currentPage >= tot) {
            currentPage = (tot - 1).coerceAtLeast(0)
            if (width > 0) pageScrollX = (currentPage * width).toFloat()
        }
        bindTimeAndCells()
        invalidate()

        // Build App Library folders & prewarm monochrome logos asynchronously so swiping never hitches
        val generation = ++folderGeneration
        if (hasFoldersPage()) {
            BgExecutor.execute {
                if (generation != folderGeneration) return@execute
                val built = AppFolders.build(context, drawerVisible, prefs)
                BgExecutor.postMain {
                    if (generation != folderGeneration || !hasFoldersPage()) return@postMain
                    folders = built
                    prewarmVisibleFolders()
                    invalidate()
                }
            }
        } else {
            folders = emptyList()
        }
    }

    private fun prewarmVisibleFolders() {
        val current = folders
        if (current.isEmpty() || !hasFoldersPage() || prefs.appLibraryLogoStyle != FolderLogoStyle.FADED_MONO) return
        val (bigPx, miniPx) = computeFolderIconSizes()
        MonochromeLogos.prewarmFolders(context, current, appRepo, bigPx, miniPx) {
            invalidate()
        }
    }

    private fun computeFolderIconSizes(): Pair<Int, Int> {
        val w = if (width > 0) width.toFloat() else context.resources.displayMetrics.widthPixels.toFloat()
        val cols = prefs.appLibraryCols
        val margin = Theme.homeMarginH
        val contentW = (w - margin * 2f).coerceAtLeast(120f)
        val colGap = Theme.dp(if (cols == 3) 10f else 14f)
        val cardW = (contentW - colGap * (cols - 1)) / cols
        val boxSz = min(cardW, Theme.dp(if (cols == 3) 106f else 148f))
        val innerPad = Theme.dp(if (cols == 3) 8f else 12f)
        val qGap = Theme.dp(if (cols == 3) 5f else 8f)
        val quadSz = (boxSz - innerPad * 2f - qGap) * 0.5f
        val bigPx = (quadSz * 0.72f).roundToInt().coerceAtLeast(16)
        val miniPx = ((quadSz - Theme.dp(3f)) * 0.44f).roundToInt().coerceAtLeast(10)
        return bigPx to miniPx
    }

    private fun bindTimeAndCells() {
        val now = System.currentTimeMillis()
        dateStr = SimpleDateFormat("EEE MMM d", Locale.US).format(Date(now))
        tempStr = weather.formattedTemperature()
        if (Theme.homeDesign.usesSignatureHeader) return
        for (cell in cells) {
            cell.bind(now)
        }
    }

    private fun snapToPage(page: Int, animate: Boolean = true) {
        val tot = totalPageCount()
        val target = page.coerceIn(0, (tot - 1).coerceAtLeast(0))
        currentPage = target
        val targetX = target * width
        pageScroller.abortAnimation()
        if (animate && width > 0) {
            val startX = pageScrollX.roundToInt()
            pageScroller.startScroll(startX, 0, targetX - startX, 0, 210)
            postInvalidateOnAnimation()
        } else {
            pageScrollX = targetX.toFloat()
            invalidate()
        }
    }

    override fun computeScroll() {
        var needsAnim = false
        if (pageScroller.computeScrollOffset()) {
            pageScrollX = pageScroller.currX.toFloat()
            if (width > 0 && pageScroller.isFinished) {
                currentPage = (pageScrollX / width).roundToInt().coerceIn(0, (totalPageCount() - 1).coerceAtLeast(0))
            }
            needsAnim = true
        }
        if (vertScroller.computeScrollOffset()) {
            val p = currentPage.coerceIn(0, pageScrollY.lastIndex)
            pageScrollY[p] = vertScroller.currY.toFloat().coerceIn(0f, pageMaxScrollY[p])
            needsAnim = true
        }
        if (needsAnim) postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, Theme.bgPaint)
        val styleId = prefs.homeStyleId
        if (styleId == PersonalWallpaper.style.id) {
            PersonalWallpaper.active?.let { PersonalWallpaper.draw(canvas, it, w, h, prefs.homeStyleStrength) }
        } else HomeStyles.getBackdropBitmap(styleId, width, height, prefs.homeStyleStrength)?.let {
            canvas.drawBitmap(it, 0f, 0f, null)
        }

        val margin = Theme.homeMarginH
        val contentW = w - margin * 2f
        val totPages = totalPageCount()
        val fPageIdx = foldersPageIdx()
        val now = System.currentTimeMillis()

        val maxPageX = max(0f, (totPages - 1) * w)
        if (pageScrollX > maxPageX) {
            pageScrollX = maxPageX
            currentPage = (totPages - 1).coerceAtLeast(0)
        }

        // 1. Clean Bottom Anchor (Search bar styled per active retro HomeDesign)
        var anchorBotY = h - bottomInset - Theme.dp(14f)
        val showHand = prefs.handButtonEnabled
        val searchTop = anchorBotY - Theme.dp(42f)
        handRect.setEmpty()
        if (showHand) {
            val left = if (prefs.homeSearchEnabled) w-margin-Theme.dp(66f) else w/2-Theme.dp(33f)
            handRect.set(left, searchTop, left+Theme.dp(66f), anchorBotY)
            val active = hands != null
            canvas.drawRect(handRect, if (active) Theme.fgPaint else Theme.bgPaint)
            DrawKit.drawCrispBorder(canvas, left, searchTop, handRect.right, anchorBotY, Theme.borderPx, Theme.fgStrokePaint)
            Fonts.applyPixel(textPaint, Theme.dp(10f), if (active) Theme.bg else Theme.fg, 0.04f)
            textPaint.textAlign = Paint.Align.CENTER
            val label = if (active) handPrompt else "HAND"
            Fonts.drawPixelText(canvas, label, handRect.centerX(), handRect.centerY() - (textPaint.ascent()+textPaint.descent())/2, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
        if (prefs.homeSearchEnabled) {
            searchRect.set(margin, searchTop, if (showHand) handRect.left - Theme.dp(9f) else w - margin, anchorBotY)
            val count = if (searchRect.width() < Theme.dp(238f)) 0 else totalDrawerAppsCount
            RetroHomeRenderer.drawRetroSearchBar(canvas, searchRect, Theme.homeDesign.chrome, count, textPaint, drawPaint)
        } else searchRect.setEmpty()
        if (prefs.homeSearchEnabled || showHand) anchorBotY = searchTop - Theme.dp(10f)

        // 2. Page Dots + subtle Lock/Unlock sign when multi-tab / widgets / edit mode active
        val showLockIndicator = prefs.multiPageEnabled || activeWidgets.isNotEmpty() || prefs.homeEditEnabled
        if (totPages > 1 || showLockIndicator) {
            anchorBotY = drawPageDotsAndLock(canvas, w * 0.5f, anchorBotY, totPages, fPageIdx, showLockIndicator)
        } else {
            lockPillRect.setEmpty()
        }

        // 3. Optional Default Launcher Banner
        val showDefaultBanner = !host.isDefaultLauncher() && currentPage < homeTabCount()
        if (showDefaultBanner) {
            val banH = Theme.dp(28f)
            val banBot = anchorBotY - Theme.dp(2f)
            val banTop = banBot - banH
            defaultBannerRect.set(margin, banTop, w - margin, banBot)
            DrawKit.drawCrispBorder(canvas, defaultBannerRect.left, defaultBannerRect.top, defaultBannerRect.right, defaultBannerRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.fg, 0.08f)
            textPaint.textAlign = Paint.Align.CENTER
            val bFm = textPaint.fontMetrics
            Fonts.drawPixelText(canvas, "SET GDRETRO AS DEFAULT LAUNCHER", defaultBannerRect.centerX(), defaultBannerRect.centerY() - (bFm.ascent + bFm.descent) * 0.5f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            pageClipBottomY = banTop - Theme.dp(6f)
        } else {
            defaultBannerRect.setEmpty()
            pageClipBottomY = anchorBotY
        }

        // 4. Optional Dynamic Island Media Pill
        var contentTopAnchor: Float
        if (mediaState.active) {
            drawDynamicIslandPill(canvas, w, contentW)
            contentTopAnchor = mediaIslandRect.bottom + Theme.dp(8f)
        } else {
            mediaIslandRect.setEmpty()
            contentTopAnchor = topInset.toFloat() + Theme.dp(6f)
        }

        // 5. Unlocked Arrange Bar (Tabs drag strip + status)
        tabChipRects.clear()
        if (isEditActive()) {
            contentTopAnchor = drawUnlockedArrangeBar(canvas, w, margin, contentW, contentTopAnchor)
        } else {
            unlockBannerRect.setEmpty()
        }

        // Reset per-frame hit targets
        activeAppHits.clear()
        activeWidgetHits.clear()
        activeFolderQuadHits.clear()
        activeFolderExpandHits.clear()
        activeFolderCardHits.clear()
        activeEmptyHits.clear()
        activeDrawBoardRect.setEmpty()
        activeWidgetRects.clear()
        settingsRect.setEmpty()
        if (currentPage != 0) {
            tempRect.setEmpty()
            hintRect.setEmpty()
            infoCellRects.clear()
        }

        // 6. Draw Visible Pages
        val firstVisible = (pageScrollX / w).toInt().coerceIn(0, (totPages - 1).coerceAtLeast(0))
        val lastVisible = ((pageScrollX + w - 1f) / w).toInt().coerceIn(0, (totPages - 1).coerceAtLeast(0))
        val clipTop = if (mediaState.active || isEditActive()) contentTopAnchor else 0f

        canvas.save()
        canvas.clipRect(0f, clipTop, w, pageClipBottomY)
        for (p in firstVisible..lastVisible) {
            val offsetX = p * w - pageScrollX
            val recordHits = (p == currentPage)
            canvas.save()
            canvas.translate(offsetX, -pageScrollY[p])
            if (p == fPageIdx) {
                drawFoldersPage(canvas, w, contentW, margin, contentTopAnchor, recordHits)
            } else {
                drawHomeTabPage(canvas, w, contentW, margin, p, contentTopAnchor, now, recordHits)
            }
            canvas.restore()
        }
        canvas.restore()

        // 7. Retro Empty-Space Draw Board Ink Trail & Launch Status Badge
        drawDrawBoardOverlay(canvas)
    }

    private fun drawUnlockedArrangeBar(
        canvas: Canvas,
        w: Float,
        margin: Float,
        contentW: Float,
        topY: Float,
    ): Float {
        val barH = Theme.dp(24f)
        unlockBannerRect.set(margin, topY, w - margin, topY + barH)
        canvas.drawRect(unlockBannerRect, Theme.fillPaint)
        Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.ink, 0.08f)
        val fm = textPaint.fontMetrics
        val base = unlockBannerRect.centerY() - (fm.ascent + fm.descent) * 0.5f
        val hintText = if (prefs.multiPageEnabled) "HOME EDIT · DRAG WIDGETS & TABS · TAP TO FINISH" else "HOME EDIT · DRAG WIDGETS & ITEMS · TAP TO FINISH"
        Fonts.drawPixelText(canvas, TextUtils.ellipsize(hintText, textPaint, contentW - Theme.dp(12f), TextUtils.TruncateAt.END).toString(), margin + Theme.dp(8f), base, textPaint)

        var y = unlockBannerRect.bottom + Theme.dp(6f)
        val nTabs = homeTabCount()
        if (prefs.multiPageEnabled && nTabs > 1) {
            val chipH = Theme.dp(34f)
            val gap = Theme.dp(6f)
            val chipW = (contentW - gap * (nTabs - 1)) / nTabs
            for (i in 0 until nTabs) {
                val cl = margin + i * (chipW + gap)
                val r = RectF(cl, y, cl + chipW, y + chipH)
                tabChipRects.add(r)
                if (i != draggingTabIdx) {
                    drawTabChip(canvas, r, i, active = (i == currentPage), floating = false)
                }
            }
            if (draggingTabIdx in 0 until nTabs) {
                val fl = (dragTabCurX - chipW * 0.5f).coerceIn(margin, w - margin - chipW)
                drawTabChip(canvas, RectF(fl, y - Theme.dp(2f), fl + chipW, y + chipH - Theme.dp(2f)), draggingTabIdx, active = true, floating = true)
            }
            y += chipH + Theme.dp(6f)
        }
        return y
    }

    private fun drawTabChip(canvas: Canvas, r: RectF, tabIdx: Int, active: Boolean, floating: Boolean) {
        if (floating || active) {
            drawPaint.style = Paint.Style.FILL
            drawPaint.color = Theme.dim
            drawPaint.alpha = if (floating) 95 else 45
            canvas.drawRect(r, drawPaint)
            drawPaint.alpha = 255
        }
        DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, if (floating) Theme.borderPx * 1.4f else Theme.borderPx, Theme.fgStrokePaint)
        Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.fg, 0.08f)
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, "T${tabIdx + 1}", r.centerX(), r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawDynamicIslandPill(canvas: Canvas, w: Float, contentW: Float) {
        val pillH = Theme.dp(30f)
        val pillW = min(contentW * 0.78f, Theme.dp(248f))
        val left = (w - pillW) * 0.5f
        val top = topInset + Theme.dp(4f)
        mediaIslandRect.set(left, top, left + pillW, top + pillH)

        val r = pillH * 0.5f
        drawPaint.style = Paint.Style.FILL
        drawPaint.color = if (Theme.isLight) Theme.bg else Theme.ink
        canvas.drawRoundRect(mediaIslandRect, r, r, drawPaint)

        drawPaint.style = Paint.Style.STROKE
        drawPaint.color = Theme.fg
        drawPaint.strokeWidth = Theme.borderPx
        canvas.drawRoundRect(mediaIslandRect, r, r, drawPaint)
        drawPaint.style = Paint.Style.FILL

        val artSz = Theme.snapInt(18f)
        val artX = left + Theme.dp(8f)
        val artY = mediaIslandRect.centerY() - artSz * 0.5f
        val rawArt = mediaState.artBitmap
        if (rawArt != null && !rawArt.isRecycled) {
            coverRect.set(artX, artY, artX + artSz, artY + artSz)
            coverClip.rewind()
            coverClip.addOval(coverRect, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(coverClip)
            canvas.drawBitmap(rawArt, null, coverRect, coverPaint)
            canvas.restore()
        } else {
            val musicBmp = Icons.getBitmap("", mediaState.title, "music", artSz)
            canvas.drawBitmap(musicBmp, artX, artY, bitmapPaint)
        }

        val eqRight = mediaIslandRect.right - Theme.dp(10f)
        val eqW = Theme.dp(10f)
        val barW = Theme.dp(2f)
        val gap = Theme.dp(1.8f)
        val eqCy = mediaIslandRect.centerY()
        drawPaint.color = Theme.fg
        if (mediaState.playing) {
            val heights = floatArrayOf(Theme.dp(6f), Theme.dp(11f), Theme.dp(8f))
            var bx = eqRight - eqW
            for (bh in heights) {
                canvas.drawRect(bx, eqCy - bh * 0.5f, bx + barW, eqCy + bh * 0.5f, drawPaint)
                bx += barW + gap
            }
        } else {
            val r = Theme.dp(5f)
            val triCx = eqRight - Theme.dp(5.5f)
            islandTriPath.reset()
            islandTriPath.moveTo(triCx - r * 0.6f, eqCy - r * 0.9f)
            islandTriPath.lineTo(triCx + r * 0.85f, eqCy)
            islandTriPath.lineTo(triCx - r * 0.6f, eqCy + r * 0.9f)
            islandTriPath.close()
            canvas.drawPath(islandTriPath, drawPaint)
        }

        val textLeft = artX + artSz + Theme.dp(7f)
        val textMaxW = (eqRight - eqW - Theme.dp(6f) - textLeft).coerceAtLeast(10f)
        val summary = if (mediaState.artist.isNotEmpty()) "${mediaState.title} · ${mediaState.artist}" else mediaState.title
        Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
        val fm = textPaint.fontMetrics
        val ell = TextUtils.ellipsize(summary, textPaint, textMaxW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(ell, textLeft, mediaIslandRect.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
    }

    private fun drawPageDotsAndLock(
        canvas: Canvas,
        cx: Float,
        botY: Float,
        totPages: Int,
        fPageIdx: Int,
        showLock: Boolean,
    ): Float {
        val dotSz = Theme.dp(5f)
        val gap = Theme.dp(8f)
        val rowH = Theme.dp(14f)
        val cy = botY - rowH * 0.5f

        val dotsW = if (totPages > 1) totPages * dotSz + (totPages - 1) * gap else 0f
        var dx = (cx - dotsW * 0.5f).roundToInt().toFloat()
        val activePage = if (width > 0) (pageScrollX / width).roundToInt().coerceIn(0, (totPages - 1).coerceAtLeast(0)) else currentPage

        if (totPages > 1) {
            for (p in 0 until totPages) {
                val pPaint = if (p == activePage) Theme.fgPaint else Theme.dimPaint
                if (p == fPageIdx) {
                    val mini = (dotSz * 0.42f).coerceAtLeast(2f)
                    val gapM = (dotSz - mini * 2f).coerceAtLeast(1f)
                    val x0 = dx
                    val y0 = cy - dotSz * 0.5f
                    canvas.drawRect(x0, y0, x0 + mini, y0 + mini, pPaint)
                    canvas.drawRect(x0 + mini + gapM, y0, x0 + mini * 2f + gapM, y0 + mini, pPaint)
                    canvas.drawRect(x0, y0 + mini + gapM, x0 + mini, y0 + mini * 2f + gapM, pPaint)
                    canvas.drawRect(x0 + mini + gapM, y0 + mini + gapM, x0 + mini * 2f + gapM, y0 + mini * 2f + gapM, pPaint)
                } else {
                    canvas.drawRect(dx, cy - dotSz * 0.5f, dx + dotSz, cy + dotSz * 0.5f, pPaint)
                }
                dx += dotSz + gap
            }
        }

        if (showLock) {
            val lockSz = Theme.dp(9.5f)
            val lockCx = if (totPages > 1) dx + Theme.dp(6f) else cx
            val editNow = isEditActive()
            drawPaint.color = if (editNow) Theme.fg else Theme.dim
            Fonts.drawLockGlyph(canvas, lockCx, cy, lockSz, editNow, drawPaint)
            lockPillRect.set(lockCx - Theme.dp(16f), cy - Theme.dp(14f), lockCx + Theme.dp(18f), cy + Theme.dp(14f))
        } else {
            lockPillRect.setEmpty()
        }

        return botY - rowH - Theme.dp(4f)
    }

    private fun drawSettingsSign(canvas: Canvas, w: Float, margin: Float, headerCy: Float, headerTop: Float, headerBot: Float, recordHits: Boolean): Float {
        val gearRadius = Theme.dp(7.5f)
        val gearCx = w - margin - gearRadius - Theme.dp(2f)
        drawPaint.color = Theme.fg
        Fonts.drawSettingsGear(canvas, gearCx, headerCy, gearRadius, drawPaint)
        if (recordHits) {
            settingsRect.set(gearCx - Theme.dp(20f), headerTop - Theme.dp(10f), w, headerBot + Theme.dp(10f))
        }
        return gearCx - gearRadius - Theme.dp(12f)
    }

    private fun drawHomeTabPage(
        canvas: Canvas,
        w: Float,
        contentW: Float,
        margin: Float,
        pageIdx: Int,
        contentTop: Float,
        now: Long,
        recordHits: Boolean,
    ) {
        val design = Theme.homeDesign
        val pageWidgets = activeWidgets.filter { it.page == pageIdx }
        val pageApps = appRepo.appsForPage(pageIdx)
        val editMode = isEditActive()
        val appItems = pageApps.map { HomeAppRenderItem(it.packageName, it.displayLabel, appRepo.iconOverride(it.key)) }

        var cursorY: Float
        if (pageIdx == 0) {
            val standalone = design.usesSignatureHeader
            val ruleY = if (standalone) {
                if (recordHits) {
                    infoCellRects.clear()
                    tempRect.setEmpty()
                    hintRect.setEmpty()
                }
                val headerEnd = SignatureHome.header(canvas, design, margin, contentTop, contentW, if (recordHits) settingsRect else null)
                if (design == HomeDesign.DIAL && appItems.isEmpty()) {
                    SignatureHome.dial(canvas, w / 2, headerEnd + Theme.dp(90f), contentW)
                    headerEnd + Theme.dp(175f)
                } else headerEnd
            } else RetroHomeRenderer.drawHomeHeader(
                canvas = canvas,
                w = w,
                margin = margin,
                headerTop = contentTop,
                design = design.chrome,
                dateStr = dateStr,
                weatherShort = weather.formattedShortTemp(prefs.weatherTempC),
                weatherFull = tempStr,
                batteryTempC = statusInfo.batteryTempC,
                weatherEnabled = prefs.weatherEnabled,
                showPhoneTemp = prefs.showPhoneTemp,
                tempUnit = prefs.tempUnit,
                textPaint = textPaint,
                drawPaint = drawPaint,
                settingsRectOut = if (recordHits) settingsRect else null,
                tempRectOut = if (recordHits) tempRect else null,
            )

            val metricItems = if (standalone) emptyList() else cells.map { HomeMetricRenderItem(it.caption(), it.value(), it.pageCount(), it.currentPage()) }
            val missingSteps = !standalone && !steps.hasAnyStepAccess()
            val missingHealth = !standalone && !healthData.hasAllMainPermissions()
            val missingUsage = !standalone && !screenTime.hasAccess()
            val hint = if (missingSteps || missingHealth || missingUsage) {
                when {
                    missingSteps && missingUsage -> "Tap -- above to allow steps, health & usage access"
                    missingSteps -> "Tap here to allow steps & Health access"
                    missingHealth -> "Tap here to connect Health (calories & sleep)"
                    else -> "Tap SCREEN TIME -- to allow usage access"
                }
            } else null

            val zoneBot = pageClipBottomY

            if (design == HomeDesign.SPLIT_DECK || design == HomeDesign.RAIL_LEFT) {
                val deckZoneTop = (ruleY + Theme.borderPx + Theme.dp(11f)).roundToInt().toFloat()
                val availDeckH = (zoneBot - deckZoneTop).coerceAtLeast(Theme.dp(120f))
                val isSpine = (design == HomeDesign.RAIL_LEFT)
                val stackW = (contentW * (if (isSpine) 0.30f else 0.36f)).roundToInt().toFloat()
                val deckGap = Theme.dp(10f)
                val rightL = margin + stackW + deckGap
                val rightW = (w - margin - rightL).coerceAtLeast(80f)

                val stackH = if (isSpine) {
                    RetroHomeRenderer.measureVerticalSpineHeight(metricItems.size)
                } else {
                    RetroHomeRenderer.measureVerticalInfoStackHeight(metricItems.size)
                }
                val hintExtra = if (hint != null) Theme.dp(20f) else 0f
                val appMetrics = RetroHomeRenderer.measureAppsBlock(
                    design = design,
                    appCount = appItems.size,
                    availZoneH = availDeckH,
                    hasWidgets = pageWidgets.isNotEmpty(),
                    isSplitSide = true,
                    apps = appItems,
                    blockW = rightW,
                    textPaint = textPaint,
                )
                val layout = HomeLayoutMath.splitDeckLayout(
                    zoneTop = deckZoneTop,
                    zoneBot = zoneBot,
                    metricsHeight = stackH + hintExtra,
                    appsHeight = appMetrics.totalHeight,
                    alignBottom = prefs.homeAppsAlignBottom,
                    gap = Theme.dp(8f),
                )
                val deckTop = layout[0]
                val appsTop = layout[1]
                val emptyTop = layout[2]
                val emptyBot = layout[3]

                drawWidgetsInEmptyZone(canvas, w, margin, contentW, emptyTop, emptyBot, pageWidgets, now, editMode, recordHits)

                val stackBot = if (isSpine) {
                    RetroHomeRenderer.drawVerticalSpineMetrics(
                        canvas = canvas,
                        left = margin,
                        stackW = stackW,
                        stackTop = deckTop,
                        cells = metricItems,
                        textPaint = textPaint,
                        drawPaint = drawPaint,
                        cellRectsOut = if (recordHits) infoCellRects else null,
                    )
                } else {
                    RetroHomeRenderer.drawVerticalInfoStack(
                        canvas = canvas,
                        left = margin,
                        stackW = stackW,
                        stackTop = deckTop,
                        cells = metricItems,
                        textPaint = textPaint,
                        cellRectsOut = if (recordHits) infoCellRects else null,
                    )
                }
                if (hint != null) {
                    Fonts.applyMono(textPaint, Theme.dp(8.5f), Theme.dim)
                    val hEll = TextUtils.ellipsize(hint, textPaint, stackW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(hEll, margin, stackBot + Theme.dp(13f), textPaint)
                    if (recordHits) hintRect.set(margin, stackBot, margin + stackW, stackBot + Theme.dp(20f))
                } else if (recordHits) {
                    hintRect.setEmpty()
                }

                val appsBot = RetroHomeRenderer.drawAppsBlock(
                    canvas = canvas,
                    left = rightL,
                    blockW = rightW,
                    appsTop = appsTop,
                    design = design,
                    apps = appItems,
                    metrics = appMetrics,
                    editMode = editMode,
                    draggingAppIdx = if (recordHits) draggingAppIdx else -1,
                    textPaint = textPaint,
                    drawPaint = drawPaint,
                    bitmapPaint = bitmapPaint,
                    onRecordAppHit = if (recordHits) { rect, i -> activeAppHits.add(PageAppHit(rect, pageApps[i])) } else null,
                )
                drawFloatingDraggedApp(canvas, recordHits, editMode, pageIdx, pageApps, design)
                cursorY = max(stackBot + hintExtra, appsBot)
            } else if (design == HomeDesign.BOTTOM_HUD) {
                val upperTop = (ruleY + Theme.borderPx + Theme.dp(12f)).roundToInt().toFloat()
                val hintExtra = if (hint != null) Theme.dp(18f) else 0f
                val hudH = RetroHomeRenderer.measureBottomHudHeight() + hintExtra
                val availUpperH = (zoneBot - hudH - Theme.dp(8f) - upperTop).coerceAtLeast(Theme.homeRowPitch)
                val appMetrics = RetroHomeRenderer.measureAppsBlock(
                    design = design,
                    appCount = appItems.size,
                    availZoneH = availUpperH,
                    hasWidgets = pageWidgets.isNotEmpty(),
                    isSplitSide = false,
                    apps = appItems,
                    blockW = contentW,
                    textPaint = textPaint,
                )
                val layout = HomeLayoutMath.bottomHudLayout(
                    upperTop = upperTop,
                    zoneBot = zoneBot,
                    hudHeight = hudH,
                    appsHeight = appMetrics.totalHeight,
                    alignBottom = prefs.homeAppsAlignBottom,
                    gap = Theme.dp(8f),
                )
                val appsTop = layout[0]
                val emptyTop = layout[1]
                val emptyBot = layout[2]
                val hudTop = layout[3]

                drawWidgetsInEmptyZone(canvas, w, margin, contentW, emptyTop, emptyBot, pageWidgets, now, editMode, recordHits)

                if (appItems.isNotEmpty()) {
                    RetroHomeRenderer.drawAppsBlock(
                        canvas = canvas,
                        left = margin,
                        blockW = contentW,
                        appsTop = appsTop,
                        design = design,
                        apps = appItems,
                        metrics = appMetrics,
                        editMode = editMode,
                        draggingAppIdx = if (recordHits) draggingAppIdx else -1,
                        textPaint = textPaint,
                        drawPaint = drawPaint,
                        bitmapPaint = bitmapPaint,
                        onRecordAppHit = if (recordHits) { rect, i -> activeAppHits.add(PageAppHit(rect, pageApps[i])) } else null,
                    )
                    drawFloatingDraggedApp(canvas, recordHits, editMode, pageIdx, pageApps, design)
                }

                val hudBot = RetroHomeRenderer.drawBottomHudTelemetry(
                    canvas = canvas,
                    margin = margin,
                    contentW = contentW,
                    hudTop = hudTop,
                    dateStr = dateStr,
                    weatherShort = if (prefs.weatherEnabled) weather.formattedShortTemp(prefs.weatherTempC) else "",
                    cells = metricItems,
                    textPaint = textPaint,
                    drawPaint = drawPaint,
                    cellRectsOut = if (recordHits) infoCellRects else null,
                )
                if (hint != null) {
                    Fonts.applyMono(textPaint, Theme.dp(9f), Theme.dim)
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(hint, w * 0.5f, hudBot + Theme.dp(12f), textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (recordHits) hintRect.set(margin, hudBot, w - margin, hudBot + Theme.dp(18f))
                } else if (recordHits) {
                    hintRect.setEmpty()
                }
                cursorY = hudBot + hintExtra
            } else {
                val boxTop = (ruleY + Theme.borderPx + Theme.dp(11f)).roundToInt().toFloat()
                val boxBot = if (standalone) ruleY else RetroHomeRenderer.drawHorizontalInfoStrip(
                    canvas = canvas,
                    margin = margin,
                    contentW = contentW,
                    boxTop = boxTop,
                    design = design.chrome,
                    cells = metricItems,
                    textPaint = textPaint,
                    drawPaint = drawPaint,
                    cellRectsOut = if (recordHits) infoCellRects else null,
                )
                if (hint != null) {
                    Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.dim)
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(hint, w * 0.5f, boxBot + Theme.dp(13f), textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (recordHits) hintRect.set(margin, boxBot, w - margin, boxBot + Theme.dp(20f))
                    cursorY = boxBot + Theme.dp(24f)
                } else {
                    if (recordHits) hintRect.setEmpty()
                    cursorY = boxBot + Theme.dp(16f)
                }

                val zoneTop = cursorY
                val availZoneH = (zoneBot - zoneTop).coerceAtLeast(Theme.homeRowPitch)
                val appMetrics = RetroHomeRenderer.measureAppsBlock(
                    design = design,
                    appCount = appItems.size,
                    availZoneH = availZoneH,
                    hasWidgets = pageWidgets.isNotEmpty(),
                    isSplitSide = false,
                    apps = appItems,
                    blockW = contentW,
                    textPaint = textPaint,
                )
                val (emptyTop, emptyBot) = HomeLayoutMath.emptyZone(
                    zoneTop = zoneTop,
                    zoneBot = zoneBot,
                    appsHeight = appMetrics.totalHeight,
                    alignBottom = prefs.homeAppsAlignBottom,
                    gap = Theme.dp(8f),
                )
                drawWidgetsInEmptyZone(canvas, w, margin, contentW, emptyTop, emptyBot, pageWidgets, now, editMode, recordHits)

                if (appItems.isNotEmpty()) {
                    val appsTop = HomeLayoutMath.appsTop(zoneTop, zoneBot, appMetrics.totalHeight, prefs.homeAppsAlignBottom)
                    cursorY = RetroHomeRenderer.drawAppsBlock(
                        canvas = canvas,
                        left = margin,
                        blockW = contentW,
                        appsTop = appsTop,
                        design = design,
                        apps = appItems,
                        metrics = appMetrics,
                        editMode = editMode,
                        draggingAppIdx = if (recordHits) draggingAppIdx else -1,
                        textPaint = textPaint,
                        drawPaint = drawPaint,
                        bitmapPaint = bitmapPaint,
                        onRecordAppHit = if (recordHits) { rect, i -> activeAppHits.add(PageAppHit(rect, pageApps[i])) } else null,
                    )
                    drawFloatingDraggedApp(canvas, recordHits, editMode, pageIdx, pageApps, design)
                }
            }
        } else {
            val headerTop = contentTop
            val chipH = Theme.dateChipH
            val ruleY = (headerTop + chipH).roundToInt().toFloat()
            val headerCy = headerTop + chipH * 0.5f

            Fonts.applyPixel(textPaint, Theme.dp(10f), Theme.dim, 0.14f)
            val pFm = textPaint.fontMetrics
            val base = headerCy - (pFm.ascent + pFm.descent) * 0.5f
            Fonts.drawPixelText(canvas, "PAGE ${pageIdx + 1}", margin, base, textPaint)
            drawSettingsSign(canvas, w, margin, headerCy, headerTop, ruleY, recordHits)
            DrawKit.drawDottedHLine(canvas, margin, w - margin, ruleY, Theme.dottedStep, Theme.fgPaint)
            cursorY = ruleY + Theme.borderPx + Theme.dp(14f)

            val zoneTop = cursorY
            val zoneBot = pageClipBottomY
            val availZoneH = (zoneBot - zoneTop).coerceAtLeast(Theme.homeRowPitch)
            val appMetrics = RetroHomeRenderer.measureAppsBlock(
                design = design,
                appCount = appItems.size,
                availZoneH = availZoneH,
                hasWidgets = pageWidgets.isNotEmpty(),
                isSplitSide = false,
                apps = appItems,
                blockW = contentW,
                textPaint = textPaint,
            )
            val (emptyTop, emptyBot) = HomeLayoutMath.emptyZone(
                zoneTop = zoneTop,
                zoneBot = zoneBot,
                appsHeight = appMetrics.totalHeight,
                alignBottom = prefs.homeAppsAlignBottom,
                gap = Theme.dp(8f),
            )
            drawWidgetsInEmptyZone(canvas, w, margin, contentW, emptyTop, emptyBot, pageWidgets, now, editMode, recordHits)

            if (appItems.isNotEmpty()) {
                val appsTop = HomeLayoutMath.appsTop(zoneTop, zoneBot, appMetrics.totalHeight, prefs.homeAppsAlignBottom)
                cursorY = RetroHomeRenderer.drawAppsBlock(
                    canvas = canvas,
                    left = margin,
                    blockW = contentW,
                    appsTop = appsTop,
                    design = design,
                    apps = appItems,
                    metrics = appMetrics,
                    editMode = editMode,
                    draggingAppIdx = if (recordHits) draggingAppIdx else -1,
                    textPaint = textPaint,
                    drawPaint = drawPaint,
                    bitmapPaint = bitmapPaint,
                    onRecordAppHit = if (recordHits) { rect, i -> activeAppHits.add(PageAppHit(rect, pageApps[i])) } else null,
                )
                drawFloatingDraggedApp(canvas, recordHits, editMode, pageIdx, pageApps, design)
            } else if (pageWidgets.isEmpty()) {
                val cy = (cursorY + pageClipBottomY) * 0.42f
                Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.dim)
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText("Empty Home page", w * 0.5f, cy, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                val btnW = Theme.dp(154f)
                val btnH = Theme.dp(34f)
                val bGap = Theme.dp(10f)
                val appBtn = RectF(w * 0.5f - btnW - bGap * 0.5f, cy + Theme.dp(18f), w * 0.5f - bGap * 0.5f, cy + Theme.dp(18f) + btnH)
                val widBtn = RectF(w * 0.5f + bGap * 0.5f, cy + Theme.dp(18f), w * 0.5f + bGap * 0.5f + btnW, cy + Theme.dp(18f) + btnH)

                drawSmallActionButton(canvas, appBtn, "+ APPS")
                drawSmallActionButton(canvas, widBtn, "+ WIDGETS")
                if (recordHits) {
                    activeEmptyHits.add(EmptyActionHit(appBtn) { onOpenEssentials(pageIdx) })
                    activeEmptyHits.add(EmptyActionHit(widBtn) { onOpenWidgetsSettings() })
                }
                cursorY = widBtn.bottom + Theme.dp(20f)
            }
        }

        pageMaxScrollY[pageIdx] = max(0f, cursorY - pageClipBottomY)
        pageScrollY[pageIdx] = pageScrollY[pageIdx].coerceIn(0f, pageMaxScrollY[pageIdx])
    }

    private fun drawWidgetsInEmptyZone(
        canvas: Canvas,
        w: Float,
        margin: Float,
        contentW: Float,
        emptyTop: Float,
        emptyBot: Float,
        pageWidgets: List<WidgetPlacement>,
        now: Long,
        editMode: Boolean,
        recordHits: Boolean,
    ) {
        if (recordHits && emptyBot - emptyTop >= Theme.dp(52f)) {
            activeDrawBoardRect.set(margin, emptyTop, w - margin, emptyBot)
        }
        if (editMode && emptyBot - emptyTop > Theme.dp(32f)) {
            DrawKit.drawDottedHLine(canvas, margin, w - margin, emptyTop, Theme.dottedStep, Theme.dimPaint)
            DrawKit.drawDottedHLine(canvas, margin, w - margin, emptyBot, Theme.dottedStep, Theme.dimPaint)
        }
        if (pageWidgets.isNotEmpty()) {
            val hits = if (recordHits) activeWidgetHits else ArrayList(0)
            widgetsRenderer.drawPageWidgetsInEmptySpace(
                canvas = canvas,
                widgets = pageWidgets,
                margin = margin,
                contentW = contentW,
                emptyTop = emptyTop,
                emptyBot = emptyBot,
                nowMillis = now,
                editMode = editMode,
                draggingWidgetId = draggingWidgetId,
                dragRect = dragRect,
                hitsOut = hits,
            )
            if (recordHits) {
                for (h in hits) activeWidgetRects.add(RectF(h.rect))
            }
        }
        if (recordHits && !editMode && prefs.drawPadEnabled && prefs.drawPadHintShown && emptyBot - emptyTop >= Theme.dp(74f)) {
            val shortcuts = prefs.drawShortcuts.keys.sorted()
            val hintKeys = if (shortcuts.isEmpty()) "DRAW" else "DRAW  " + shortcuts.take(5).joinToString(" · ")
            Fonts.applyPixel(textPaint, Theme.dp(8f), Theme.dim, 0.12f)
            val prevAlpha = textPaint.alpha
            textPaint.alpha = 115
            textPaint.textAlign = Paint.Align.RIGHT
            val tickLen = Theme.dp(5f)
            val bY = emptyBot - Theme.dp(6f)
            // Tiny bottom corner guide brackets in empty draw zone
            drawPaint.style = Paint.Style.FILL
            drawPaint.color = Theme.dim
            drawPaint.alpha = 85
            canvas.drawRect(margin, bY - tickLen, margin + 1.5f, bY, drawPaint)
            canvas.drawRect(margin, bY - 1.5f, margin + tickLen, bY, drawPaint)
            canvas.drawRect(w - margin - 1.5f, bY - tickLen, w - margin, bY, drawPaint)
            canvas.drawRect(w - margin - tickLen, bY - 1.5f, w - margin, bY, drawPaint)
            drawPaint.alpha = 255
            canvas.drawText(hintKeys, w - margin - Theme.dp(8f), bY - Theme.dp(4f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.alpha = prevAlpha
        }
    }

    private fun drawDrawBoardOverlay(canvas: Canvas) {
        if (drawStrokes.isNotEmpty()) {
            drawTrailPaint.color = Theme.fg
            drawTrailPaint.strokeWidth = Theme.dp(3.4f)
            for (stroke in drawStrokes) {
                if (stroke.size < 2) continue
                drawTrailPath.reset()
                drawTrailPath.moveTo(stroke[0].x, stroke[0].y)
                for (i in 1 until stroke.size) {
                    drawTrailPath.lineTo(stroke[i].x, stroke[i].y)
                }
                canvas.drawPath(drawTrailPath, drawTrailPaint)
            }
            val tip = drawStrokes.lastOrNull()?.lastOrNull()
            if (tip != null) {
                val r = Theme.dp(3.5f)
                drawPaint.style = Paint.Style.FILL
                drawPaint.color = Theme.fg
                canvas.drawRect(tip.x - r, tip.y - r, tip.x + r, tip.y + r, drawPaint)
            }
        }
        val msg = drawToastText
        if (!msg.isNullOrEmpty()) {
            val anchor = if (!activeDrawBoardRect.isEmpty) activeDrawBoardRect else RectF(Theme.homeMarginH, pageClipBottomY - Theme.dp(80f), width - Theme.homeMarginH, pageClipBottomY)
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.ink, 0.08f)
            val tw = textPaint.measureText(msg)
            val pillW = min(width - Theme.homeMarginH * 2f, tw + Theme.dp(24f))
            val pillH = Theme.dp(28f)
            val cx = anchor.centerX()
            val cy = anchor.centerY()
            val pr = RectF(cx - pillW * 0.5f, cy - pillH * 0.5f, cx + pillW * 0.5f, cy + pillH * 0.5f)
            canvas.drawRect(pr, Theme.fillPaint)
            DrawKit.drawCrispBorder(canvas, pr.left, pr.top, pr.right, pr.bottom, Theme.borderPx, Theme.bgPaint.apply { style = Paint.Style.STROKE; strokeWidth = Theme.borderPx })
            Theme.bgPaint.style = Paint.Style.FILL
            val fm = textPaint.fontMetrics
            textPaint.textAlign = Paint.Align.CENTER
            Fonts.drawPixelText(canvas, msg, pr.centerX(), pr.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
    }

    private fun navigateFromStroke(stroke: List<DrawGestureRecognizer.StrokePt>): Boolean {
        if (pageMaxScrollY[currentPage] <= 0.5f && prefs.appDrawerEnabled &&
            DrawGestureRecognizer.isUpwardDrawerSwipe(stroke, Theme.dp(56f))) {
            drawStrokes.clear()
            invalidate()
            onOpenDrawer()
            return true
        }
        if (totalPageCount() > 1) {
            val dir = DrawGestureRecognizer.isHorizontalPageSwipe(stroke, width * 0.16f)
            if (dir != 0) {
                drawStrokes.clear()
                snapToPage(downPage + dir, animate = true)
                return true
            }
        }
        return false
    }

    private fun finalizeDrawStrokes() {
        removeCallbacks(pendingDrawFinalizeRunnable)
        if (drawStrokes.isEmpty()) return
        val copy = drawStrokes.map { it.toList() }
        drawStrokes.clear()
        val shortcuts = prefs.drawShortcuts
        val match = DrawGestureRecognizer.recognize(copy, shortcuts.keys, prefs.customDrawTemplates, sensitivity = prefs.gestureSensitivity)
        if (copy.size == 1 && (match == null || match.letter == "I" || shortcuts[match.letter].isNullOrBlank()) &&
            navigateFromStroke(copy.first())) return
        if (match != null && !shortcuts[match.letter].isNullOrBlank()) {
            val launched = appRepo.launchDrawShortcut(
                letter = match.letter,
                onOpenSearch = onOpenSearch,
                onOpenDrawer = onOpenDrawer,
                onOpenInsights = { host.openInsights() },
                onOpenSettings = onOpenSettings,
            )
            if (launched != null) {
                performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                drawToastText = "${match.letter} -> ${launched.uppercase()}"
                removeCallbacks(clearDrawToastRunnable)
                postDelayed(clearDrawToastRunnable, 1100L)
            }
        } else {
            drawToastText = if (match == null) "NO CLEAR MATCH" else "${match.letter.take(12)} · UNASSIGNED"
            removeCallbacks(clearDrawToastRunnable)
            postDelayed(clearDrawToastRunnable, 800L)
        }
        invalidate()
    }

    private fun drawFloatingDraggedApp(
        canvas: Canvas,
        recordHits: Boolean,
        editMode: Boolean,
        pageIdx: Int,
        pageApps: List<AppEntry>,
        design: HomeDesign,
    ) {
        if (!recordHits || !editMode || draggingAppIdx !in pageApps.indices) return
        val app = pageApps[draggingAppIdx]
        if (!design.showsIcons) {
            Fonts.applyMono(textPaint, Theme.dp(13f), Theme.ink)
            val pillW = textPaint.measureText(app.displayLabel) + Theme.dp(20f)
            val pillH = Theme.dp(30f)
            val fx = dragItemCurX - pillW * 0.5f
            val fy = dragItemCurY + pageScrollY[pageIdx] - pillH * 0.5f
            canvas.drawRect(fx, fy, fx + pillW, fy + pillH, Theme.fillPaint)
            val fm = textPaint.fontMetrics
            canvas.drawText(app.displayLabel, fx + Theme.dp(10f), fy + pillH * 0.5f - (fm.ascent + fm.descent) * 0.5f, textPaint)
        } else {
            val iconSz = Theme.homeIconSize
            val bmp = Icons.getBitmap(app.packageName, app.displayLabel, appRepo.iconOverride(app.key), iconSz)
            val fx = (dragItemCurX - iconSz * 0.5f).roundToInt().toFloat()
            val fy = (dragItemCurY - iconSz * 0.5f + pageScrollY[pageIdx]).roundToInt().toFloat()
            DrawKit.drawCrispBorder(canvas, fx - 4f, fy - 4f, fx + iconSz + 4f, fy + iconSz + 4f, Theme.borderPx, Theme.fgStrokePaint)
            canvas.drawBitmap(bmp, fx, fy, bitmapPaint)
        }
    }

    private fun drawSmallActionButton(canvas: Canvas, r: RectF, text: String) {
        DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
        Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.fg, 0.08f)
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, text, r.centerX(), r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawFoldersPage(
        canvas: Canvas,
        w: Float,
        contentW: Float,
        margin: Float,
        contentTop: Float,
        recordHits: Boolean,
    ) {
        val headerTop = contentTop
        val chipH = Theme.dateChipH
        val ruleY = (headerTop + chipH).roundToInt().toFloat()
        val headerCy = headerTop + chipH * 0.5f

        Fonts.applyMono(textPaint, Theme.dp(15.5f), Theme.fg)
        val tFm = textPaint.fontMetrics
        val titleBase = headerCy - (tFm.ascent + tFm.descent) * 0.5f
        canvas.drawText("App Library", margin, titleBase, textPaint)

        val countRightEdge = drawSettingsSign(canvas, w, margin, headerCy, headerTop, ruleY, recordHits)
        textPaint.textAlign = Paint.Align.RIGHT
        Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.1f)
        val cFm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, "${folders.size} FOLDERS", countRightEdge, headerCy - (cFm.ascent + cFm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        DrawKit.drawDottedHLine(canvas, margin, w - margin, ruleY, Theme.dottedStep, Theme.fgPaint)

        val y = ruleY + Theme.borderPx + Theme.dp(14f)
        val cols = prefs.appLibraryCols
        val showTitles = prefs.appLibraryShowTitles
        val logoStyle = prefs.appLibraryLogoStyle

        val colGap = Theme.dp(if (cols == 3) 10f else 14f)
        val cardW = (contentW - colGap * (cols - 1)) / cols
        val boxSz = min(cardW, Theme.dp(if (cols == 3) 106f else 148f))
        val titleGap = if (showTitles) Theme.dp(34f) else Theme.dp(14f)
        val rowPitch = boxSz + titleGap
        val innerPad = Theme.dp(if (cols == 3) 8f else 12f)
        val qGap = Theme.dp(if (cols == 3) 5f else 8f)
        val quadSz = (boxSz - innerPad * 2f - qGap) * 0.5f
        val bigIconPx = (quadSz * 0.72f).roundToInt().coerceAtLeast(16)
        val miniIconPx = ((quadSz - Theme.dp(3f)) * 0.44f).roundToInt().coerceAtLeast(10)

        val scroll = pageScrollY[foldersPageIdx()]
        for (i in folders.indices) {
            val col = i % cols
            val row = i / cols
            val cx = margin + col * (cardW + colGap)
            val bx = (cx + (cardW - boxSz) * 0.5f).roundToInt().toFloat()
            val by = (y + row * rowPitch).roundToInt().toFloat()
            if (by + rowPitch < scroll) continue
            if (by > scroll + pageClipBottomY) break

            subtlePaint.style = Paint.Style.FILL
            subtlePaint.color = Theme.dim
            subtlePaint.alpha = 20
            canvas.drawRect(bx, by, bx + boxSz, by + boxSz, subtlePaint)
            subtlePaint.alpha = 255
            DrawKit.drawCrispBorder(canvas, bx, by, bx + boxSz, by + boxSz, Theme.borderPx, Theme.fgStrokePaint)

            val folder = folders[i]
            val fApps = folder.apps
            if (recordHits) {
                activeFolderCardHits.add(RectF(bx, by, bx + boxSz, by + boxSz + if (showTitles) Theme.dp(24f) else 0f) to folder)
            }

            if (logoStyle == FolderLogoStyle.TEXT) {
                // Minimal 3-line text list inside the folder card
                val txtPad = Theme.dp(10f)
                val availW = boxSz - txtPad * 2f
                val maxShow = if (cols == 3) 3 else 4
                val stepY = (boxSz - txtPad * 2f) / maxShow
                Fonts.applyMono(textPaint, Theme.dp(if (cols == 3) 9.5f else 11f), Theme.fg)
                val fm = textPaint.fontMetrics
                for (m in 0 until min(maxShow, fApps.size)) {
                    val app = fApps[m]
                    val ry = by + txtPad + (m + 0.5f) * stepY
                    val base = ry - (fm.ascent + fm.descent) * 0.5f
                    val ell = TextUtils.ellipsize(app.displayLabel, textPaint, availW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(ell, bx + txtPad, base, textPaint)
                    if (recordHits) {
                        val directApp = if (m < maxShow - 1 || fApps.size <= maxShow) app else null
                        activeFolderQuadHits.add(FolderQuadHit(RectF(bx, by + txtPad + m * stepY, bx + boxSz, by + txtPad + (m + 1) * stepY), directApp, folder))
                    }
                }
            } else {
                canvas.save()
                canvas.clipRect(bx + Theme.borderPx, by + Theme.borderPx, bx + boxSz - Theme.borderPx, by + boxSz - Theme.borderPx)

                for (q in 0 until 3) {
                    val app = fApps.getOrNull(q) ?: continue
                    val qr = q / 2
                    val qc = q % 2
                    val ql = bx + innerPad + qc * (quadSz + qGap)
                    val qt = by + innerPad + qr * (quadSz + qGap)
                    drawFolderAppIcon(canvas, app, ql, qt, quadSz, bigIconPx, subtle = false, style = logoStyle)
                    if (recordHits) {
                        activeFolderQuadHits.add(FolderQuadHit(RectF(ql, qt, ql + quadSz, qt + quadSz), app, folder))
                    }
                }

                val q3L = bx + innerPad + quadSz + qGap
                val q3T = by + innerPad + quadSz + qGap
                if (fApps.size <= 4) {
                    val fourth = fApps.getOrNull(3)
                    if (fourth != null) {
                        drawFolderAppIcon(canvas, fourth, q3L, q3T, quadSz, bigIconPx, subtle = false, style = logoStyle)
                        if (recordHits) {
                            activeFolderQuadHits.add(FolderQuadHit(RectF(q3L, q3T, q3L + quadSz, q3T + quadSz), fourth, folder))
                        }
                    }
                } else {
                    val mGap = Theme.dp(3f)
                    val mCell = (quadSz - mGap) * 0.5f
                    for (m in 0 until 4) {
                        val mApp = fApps.getOrNull(3 + m) ?: break
                        val mr = m / 2
                        val mc = m % 2
                        val ml = q3L + mc * (mCell + mGap)
                        val mt = q3T + mr * (mCell + mGap)
                        drawFolderAppIcon(canvas, mApp, ml, mt, mCell, miniIconPx, subtle = true, style = logoStyle)
                    }
                    if (recordHits) {
                        activeFolderQuadHits.add(FolderQuadHit(RectF(q3L, q3T, q3L + quadSz, q3T + quadSz), null, folder))
                    }
                }
                canvas.restore()
            }

            if (showTitles) {
                Fonts.applyMono(textPaint, Theme.dp(if (cols == 3) 9.5f else 10.5f), Theme.fg)
                textPaint.textAlign = Paint.Align.CENTER
                val labelBase = by + boxSz + Theme.dp(17f)
                val ellTitle = TextUtils.ellipsize(folder.title, textPaint, boxSz, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellTitle, bx + boxSz * 0.5f, labelBase, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                if (recordHits) {
                    activeFolderExpandHits.add(RectF(bx, by + boxSz, bx + boxSz, by + rowPitch) to folder)
                }
            }
        }

        val totalRows = ceil(folders.size / cols.toFloat()).toInt().coerceAtLeast(1)
        val totalBottom = y + totalRows * rowPitch + Theme.dp(8f)
        val fIdx = foldersPageIdx()
        if (fIdx in pageMaxScrollY.indices) {
            pageMaxScrollY[fIdx] = max(0f, totalBottom - pageClipBottomY)
            pageScrollY[fIdx] = pageScrollY[fIdx].coerceIn(0f, pageMaxScrollY[fIdx])
        }
    }

    private fun drawFolderAppIcon(
        canvas: Canvas,
        app: AppEntry,
        ql: Float,
        qt: Float,
        slotSz: Float,
        iconPx: Int,
        subtle: Boolean,
        style: FolderLogoStyle,
    ) {
        val ix = (ql + (slotSz - iconPx) * 0.5f).roundToInt().toFloat()
        val iy = (qt + (slotSz - iconPx) * 0.5f).roundToInt().toFloat()
        if (style == FolderLogoStyle.PIXEL) {
            val pix = Icons.getBitmap(app.packageName, app.displayLabel, appRepo.iconOverride(app.key), iconPx)
            fadedBitmapPaint.alpha = if (subtle) 125 else 195
            canvas.drawBitmap(pix, ix, iy, fadedBitmapPaint)
            fadedBitmapPaint.alpha = 255
        } else {
            val cached = MonochromeLogos.getFadedLogoNonBlocking(context, app, appRepo.iconOverride(app.key), iconPx, subtle) {
                invalidate()
            }
            if (cached != null) {
                canvas.drawBitmap(cached, ix, iy, fadedBitmapPaint)
            } else {
                // Lightweight zero-alloc placeholder while async prewarm finishes
                subtlePaint.style = Paint.Style.STROKE
                subtlePaint.strokeWidth = Theme.dp(1f)
                subtlePaint.color = Theme.dim
                subtlePaint.alpha = 90
                canvas.drawRect(ix + 2f, iy + 2f, ix + iconPx - 2f, iy + iconPx - 2f, subtlePaint)
                subtlePaint.alpha = 255
                subtlePaint.style = Paint.Style.FILL
            }
        }
    }

    private fun moveWidget(x: Float, y: Float) {
        val hit = activeWidgetHits.firstOrNull { it.widget.id == draggingWidgetId } ?: return
        dragRect.set(hit.rect)
        dragRect.offsetTo(
            (x - dragWidgetOffX).coerceIn(hit.emptyLeft, max(hit.emptyLeft, hit.emptyRight - hit.rect.width())),
            (y + pageScrollY[currentPage] - dragWidgetOffY).coerceIn(hit.emptyTop, max(hit.emptyTop, hit.emptyBot - hit.rect.height()))
        )
    }

    private fun dropWidget() {
        val hit = activeWidgetHits.firstOrNull { it.widget.id == draggingWidgetId } ?: return
        val others = activeWidgetHits.filter { it.widget.id != draggingWidgetId }
        val w = dragRect.width()
        val h = dragRect.height()
        val gap = Theme.dp(10f)
        // A full row still allows two equal-sized widgets to trade places.
        val swap = others.firstOrNull {
            it.widget.size == hit.widget.size && it.rect.contains(dragRect.centerX(), dragRect.centerY()) &&
                abs(it.rect.width() - w) < 1f && abs(it.rect.height() - h) < 1f
        }
        val xs = mutableListOf(dragRect.left, hit.emptyLeft, hit.emptyRight - w)
        val ys = mutableListOf(dragRect.top, hit.emptyTop, hit.emptyBot - h)
        for (other in others) {
            xs.add(other.rect.right + gap)
            xs.add(other.rect.left - w - gap)
            ys.add(other.rect.bottom + gap)
            ys.add(other.rect.top - h - gap)
        }
        var best = Float.POSITIVE_INFINITY
        val target = RectF()
        for (left in xs) for (top in ys) {
            if (left < hit.emptyLeft - 0.5f || left+w > hit.emptyRight+0.5f ||
                top < hit.emptyTop - 0.5f || top+h > hit.emptyBot+0.5f) continue
            val dx = left - dragRect.left
            val dy = top - dragRect.top
            if (dx*dx + dy*dy >= best) continue
            if (others.any { left < it.rect.right-1 && left+w > it.rect.left+1 &&
                    top < it.rect.bottom-1 && top+h > it.rect.top+1 }) continue
            target.set(left, top, left+w, top+h)
            best = dx*dx + dy*dy
        }
        if (swap != null) target.set(swap.rect)
        else if (!best.isFinite()) return
        // Pin visible neighbours too so automatic packing cannot move them on release.
        val hits = activeWidgetHits.associateBy { it.widget.id }
        activeWidgets = prefs.widgetPlacements.map { item ->
            val box = hits[item.id] ?: return@map item
            val r = when (item.id) {
                draggingWidgetId -> target
                swap?.widget?.id -> widgetOrigin
                else -> box.rect
            }
            val slackX = max(1f, box.emptyRight - box.emptyLeft - r.width())
            val slackY = max(1f, box.emptyBot - box.emptyTop - r.height())
            item.copy(normX = ((r.left-box.emptyLeft)/slackX).coerceIn(0f,1f),
                normY = ((r.top-box.emptyTop)/slackY).coerceIn(0f,1f))
        }
        prefs.widgetPlacements = activeWidgets
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        val totPages = totalPageCount()
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            handTap = handRect.contains(x, y)
            if (handTap) {
                removeCallbacks(pendingDrawFinalizeRunnable)
                drawStrokes.clear()
            } else if (hands != null) stopHands()
        }
        if (handTap) {
            if (event.actionMasked == MotionEvent.ACTION_UP && handRect.contains(x, y)) toggleHands()
            if (event.actionMasked == MotionEvent.ACTION_CANCEL || event.actionMasked == MotionEvent.ACTION_UP) handTap = false
            return true
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val wasMoving = !pageScroller.isFinished || !vertScroller.isFinished
                pageScroller.abortAnimation()
                vertScroller.abortAnimation()
                downX = x
                downY = y
                lastX = x
                lastY = y
                downPage = if (width > 0) (pageScrollX / width).roundToInt().coerceIn(0, (totPages - 1).coerceAtLeast(0)) else currentPage
                dragAxis = DragAxis.NONE
                longPressFired = false
                suppressTap = wasMoving

                val p = currentPage.coerceIn(0, pageScrollY.lastIndex)
                downAtVertTop = pageScrollY[p] <= 0.5f
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }

                downAppIndex = -1
                downInfoCellIndex = -1
                downWidgetIndex = -1
                downFolder = null
                draggingTabIdx = -1
                draggingAppIdx = -1
                draggingWidgetId = null
                downInEmptyDrawPad = false

                // If edit/arrange mode is active, check draggable tab chip, widget, or app
                if (isEditActive()) {
                    removeCallbacks(pendingDrawFinalizeRunnable)
                    drawStrokes.clear()
                    scheduleIdleRelock()
                    val tIdx = tabChipRects.indexOfFirst { it.contains(x, y) }
                    if (tIdx >= 0) {
                        draggingTabIdx = tIdx
                        dragTabCurX = x
                        dragAxis = DragAxis.DRAG_TAB
                        suppressTap = true
                        return true
                    }
                    if (!suppressTap && y < pageClipBottomY && p < homeTabCount()) {
                        val contentY = y + pageScrollY[p]
                        downAppIndex = activeAppHits.indexOfFirst { it.rect.contains(x, contentY) }
                        if (downAppIndex < 0) {
                            downWidgetIndex = activeWidgetHits.indexOfFirst { it.rect.contains(x, contentY) }
                            if (downWidgetIndex >= 0) {
                                val hit = activeWidgetHits[downWidgetIndex]
                                widgetOrigin.set(hit.rect)
                                dragWidgetOffX = x - hit.rect.left
                                dragWidgetOffY = contentY - hit.rect.top
                            }
                        }
                    }
                    return true
                }

                if (!suppressTap && y < pageClipBottomY && !mediaIslandRect.contains(x, y) && !lockPillRect.contains(x, y)) {
                    val contentY = y + pageScrollY[p]
                    if (!settingsRect.contains(x, contentY)) {
                        if (p == foldersPageIdx()) {
                            removeCallbacks(pendingDrawFinalizeRunnable)
                            drawStrokes.clear()
                            downFolder = activeFolderCardHits.firstOrNull { it.first.contains(x, contentY) }?.second
                            if (downFolder != null) {
                                postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                            }
                        } else {
                            downAppIndex = activeAppHits.indexOfFirst { it.rect.contains(x, contentY) }
                            if (downAppIndex < 0) {
                                downWidgetIndex = activeWidgetHits.indexOfFirst { it.rect.contains(x, contentY) }
                            }
                            if (downAppIndex < 0 && downWidgetIndex < 0 && p == 0) {
                                downInfoCellIndex = infoCellRects.indexOfFirst { it.contains(x, contentY) }
                            }
                            if (downAppIndex >= 0 || downInfoCellIndex >= 0 || downWidgetIndex >= 0) {
                                removeCallbacks(pendingDrawFinalizeRunnable)
                                drawStrokes.clear()
                                postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                            } else if (
                                prefs.drawPadEnabled &&
                                pageMaxScrollY[p] <= 0.5f &&
                                activeDrawBoardRect.contains(x, contentY) &&
                                !tempRect.contains(x, contentY) &&
                                !hintRect.contains(x, contentY)
                            ) {
                                downInEmptyDrawPad = true
                                if (drawStrokes.isNotEmpty()) {
                                    removeCallbacks(pendingDrawFinalizeRunnable)
                                    val nextStroke = ArrayList<DrawGestureRecognizer.StrokePt>()
                                    nextStroke.add(DrawGestureRecognizer.StrokePt(x, y))
                                    drawStrokes.add(nextStroke)
                                    dragAxis = DragAxis.DRAW_STROKE
                                    suppressTap = true
                                }
                            }
                        }
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dxDown = x - downX
                val dyDown = y - downY

                if (dragAxis == DragAxis.DRAW_STROKE) {
                    val cur = drawStrokes.lastOrNull()
                    if (cur != null) {
                        if (cur.appendSamples(event)) invalidate()

                    }
                    return true
                }

                if (dragAxis == DragAxis.DRAG_TAB) {
                    dragTabCurX = x
                    val overIdx = tabChipRects.indexOfFirst { x >= it.left && x <= it.right }
                    if (overIdx >= 0 && overIdx != draggingTabIdx && overIdx < homeTabCount()) {
                        prefs.moveHomeTab(draggingTabIdx, overIdx, homeTabCount())
                        draggingTabIdx = overIdx
                        if (currentPage < homeTabCount()) {
                            currentPage = overIdx
                            if (width > 0) pageScrollX = (overIdx * width).toFloat()
                        }
                        refreshData()
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    invalidate()
                    return true
                }

                if (dragAxis == DragAxis.DRAG_APP) {
                    dragItemCurX = x
                    dragItemCurY = y
                    val p = currentPage.coerceIn(0, homeTabCount() - 1)
                    val contentY = y + pageScrollY[p]
                    val targetIdx = activeAppHits.indexOfFirst { it.rect.contains(x, contentY) }
                    if (targetIdx >= 0 && targetIdx != draggingAppIdx) {
                        val keys = activeAppHits.map { it.app.key }.toMutableList()
                        val moved = keys.removeAt(draggingAppIdx)
                        keys.add(targetIdx, moved)
                        appRepo.setPageAppsOrder(p, keys)
                        draggingAppIdx = targetIdx
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    invalidate()
                    return true
                }

                if (dragAxis == DragAxis.DRAG_WIDGET) {
                    moveWidget(x, y)
                    invalidate()
                    return true
                }

                if (!suppressTap && (abs(dxDown) > touchSlop || abs(dyDown) > touchSlop)) {
                    suppressTap = true
                    // Cancel the timer without clearing the touched app or widget.
                    removeCallbacks(longPressRunnable)
                    if (isEditActive() && currentPage < homeTabCount()) {
                        if (downAppIndex in activeAppHits.indices) {
                            draggingAppIdx = downAppIndex
                            dragItemCurX = x
                            dragItemCurY = y
                            dragAxis = DragAxis.DRAG_APP
                            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            invalidate()
                            return true
                        }
                        if (downWidgetIndex in activeWidgetHits.indices) {
                            draggingWidgetId = activeWidgetHits[downWidgetIndex].widget.id
                            dragAxis = DragAxis.DRAG_WIDGET
                            moveWidget(x, y)
                            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            invalidate()
                            return true
                        }
                    }
                }

                if (dragAxis == DragAxis.NONE) {
                    // Horizontal paging has a lower threshold than drag initiation.
                    if (isEditActive() && !suppressTap && (downAppIndex >= 0 || downWidgetIndex >= 0)) return true
                    if (downInEmptyDrawPad && (abs(dxDown) > touchSlop || abs(dyDown) > touchSlop)) {
                        val s = ArrayList<DrawGestureRecognizer.StrokePt>()
                        s.add(DrawGestureRecognizer.StrokePt(downX, downY))
                        s.appendSamples(event)
                        drawStrokes.add(s)
                        dragAxis = DragAxis.DRAW_STROKE
                        drawToastText = null
                        removeCallbacks(clearDrawToastRunnable)
                        invalidate()
                        return true
                    } else if (!downInEmptyDrawPad && totPages > 1 && abs(dxDown) > touchSlop * 0.75f && abs(dxDown) > abs(dyDown) && downY < pageClipBottomY) {
                        dragAxis = DragAxis.HORIZ_PAGE
                    } else if (abs(dyDown) > touchSlop) {
                        dragAxis = DragAxis.VERT
                    }
                }

                if (dragAxis == DragAxis.HORIZ_PAGE) {
                    val maxX = max(0f, (totPages - 1) * width.toFloat())
                    pageScrollX = (pageScrollX + (lastX - x)).coerceIn(0f, maxX)
                    lastX = x
                    invalidate()
                } else if (dragAxis == DragAxis.VERT) {
                    val p = currentPage.coerceIn(0, pageScrollY.lastIndex)
                    if (pageMaxScrollY[p] > 0f) {
                        pageScrollY[p] = (pageScrollY[p] + (lastY - y)).coerceIn(0f, pageMaxScrollY[p])
                        invalidate()
                    }
                    lastY = y
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                clearLongPress()
                recycleTracker()
                if (dragAxis == DragAxis.HORIZ_PAGE && width > 0) {
                    snapToPage((pageScrollX / width).roundToInt(), animate = true)
                }
                if (dragAxis == DragAxis.DRAW_STROKE) {
                    removeCallbacks(pendingDrawFinalizeRunnable)
                    drawStrokes.clear()
                }
                downInEmptyDrawPad = false
                draggingTabIdx = -1
                draggingAppIdx = -1
                draggingWidgetId = null
                dragAxis = DragAxis.NONE
                suppressTap = false
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                val fired = longPressFired
                val idx = downAppIndex
                val wIdx = downWidgetIndex
                clearLongPress()

                if (dragAxis == DragAxis.DRAW_STROKE) {
                    recycleTracker()
                    dragAxis = DragAxis.NONE
                    suppressTap = false
                    downInEmptyDrawPad = false
                    val cur = drawStrokes.lastOrNull()
                    if (cur != null) {
                        val endPt = if (cur.size == 1 && kotlin.math.hypot(x - cur[0].x, y - cur[0].y) < 2f) {
                            DrawGestureRecognizer.StrokePt(x + 2f, y + 2f)
                        } else {
                            DrawGestureRecognizer.StrokePt(x, y)
                        }
                        cur.add(endPt)
                    }
                    val keys = prefs.drawShortcuts.keys
                    val samples = prefs.customDrawTemplates
                    val extend = DrawGestureRecognizer.shouldWaitForExtendedStroke(drawStrokes, keys, samples)
                    // A short crossbar can start a letter. Reserve fast, long flicks for navigation.
                    if (drawStrokes.size == 1) {
                        val first = drawStrokes.first()
                        val travel = kotlin.math.hypot(x - downX, y - downY)
                        val flick = event.eventTime - event.downTime < 190 && travel > width * 0.33f
                        if ((!extend || flick) && navigateFromStroke(first)) return true
                    }
                    if (extend) {
                        removeCallbacks(pendingDrawFinalizeRunnable)
                        postDelayed(pendingDrawFinalizeRunnable, 480L)
                        invalidate()
                        return true
                    }
                    finalizeDrawStrokes()
                    return true
                }

                if (dragAxis == DragAxis.DRAG_TAB || dragAxis == DragAxis.DRAG_APP || dragAxis == DragAxis.DRAG_WIDGET) {
                    if (dragAxis == DragAxis.DRAG_WIDGET) {
                        moveWidget(x, y)
                        dropWidget()
                    }
                    recycleTracker()
                    draggingTabIdx = -1
                    draggingAppIdx = -1
                    draggingWidgetId = null
                    dragAxis = DragAxis.NONE
                    suppressTap = false

                    scheduleDropAutoRelock()
                    invalidate()
                    return true
                }

                if (dragAxis == DragAxis.HORIZ_PAGE) {
                    var vx = 0f
                    velocityTracker?.let { vt ->
                        vt.computeCurrentVelocity(1000, maxFlingVel.toFloat())
                        vx = vt.xVelocity
                    }
                    recycleTracker()
                    dragAxis = DragAxis.NONE
                    suppressTap = false
                    if (width > 0) {
                        val dx = x - downX
                        val wF = width.toFloat()
                        val target = when {
                            vx < -minFlingVel * 0.55f || dx <= -wF * 0.14f -> downPage + 1
                            vx > minFlingVel * 0.55f || dx >= wF * 0.14f -> downPage - 1
                            else -> (pageScrollX / wF).roundToInt()
                        }
                        snapToPage(target, animate = true)
                    }
                    return true
                }

                if (dragAxis == DragAxis.VERT) {
                    val p = currentPage.coerceIn(0, pageScrollY.lastIndex)
                    val maxV = pageMaxScrollY[p]
                    var vy = 0
                    velocityTracker?.let { vt ->
                        vt.computeCurrentVelocity(1000, maxFlingVel.toFloat())
                        vy = -vt.yVelocity.toInt()
                    }
                    recycleTracker()
                    dragAxis = DragAxis.NONE
                    suppressTap = false

                    val dyUp = downY - y
                    val dx = x - downX
                    if (maxV <= 0.5f && dyUp > Theme.dp(48f) && dyUp > abs(dx) * 1.3f && prefs.appDrawerEnabled && p < homeTabCount()) {
                        onOpenDrawer()
                        return true
                    }
                    if (maxV > 0f && abs(vy) > minFlingVel) {
                        vertScroller.fling(0, pageScrollY[p].roundToInt(), 0, vy, 0, 0, 0, maxV.roundToInt())
                        postInvalidateOnAnimation()
                    }
                    return true
                }

                recycleTracker()
                val canTap = !suppressTap && !fired
                suppressTap = false
                if (!canTap) return true

                val dyUp = downY - y
                val dx = x - downX
                val p = currentPage.coerceIn(0, pageScrollY.lastIndex)
                if (abs(dx) > touchSlop || abs(dyUp) > touchSlop) {
                    return true
                }

                when {
                    lockPillRect.contains(x, y) -> {
                        val next = !isEditActive()
                        layoutUnlocked = next
                        prefs.homeEditEnabled = next
                        if (next) {
                            scheduleIdleRelock()
                        } else {
                            removeCallbacks(autoRelockRunnable)
                            removeCallbacks(idleRelockRunnable)
                        }
                        invalidate()
                    }
                    isEditActive() && unlockBannerRect.contains(x, y) -> {
                        layoutUnlocked = false
                        prefs.homeEditEnabled = false
                        removeCallbacks(autoRelockRunnable)
                        removeCallbacks(idleRelockRunnable)
                        invalidate()
                    }
                    isEditActive() && tabChipRects.any { it.contains(x, y) } -> {
                        val tappedTab = tabChipRects.indexOfFirst { it.contains(x, y) }
                        if (tappedTab in 0 until homeTabCount()) {
                            snapToPage(tappedTab, animate = true)
                            scheduleIdleRelock()
                        }
                    }
                    mediaIslandRect.contains(x, y) -> {
                        openExpandedMedia()
                    }
                    searchRect.contains(x, y) -> {
                        onOpenSearch()
                    }
                    defaultBannerRect.contains(x, y) -> {
                        host.requestDefaultLauncher()
                    }
                    y < pageClipBottomY -> {
                        val contentY = y + pageScrollY[p]
                        if (settingsRect.contains(x, contentY)) {
                            onOpenSettings()
                            return true
                        }
                        if (p == foldersPageIdx()) {
                            for (qHit in activeFolderQuadHits) {
                                if (qHit.rect.contains(x, contentY)) {
                                    if (qHit.app != null) {
                                        host.launchApp(qHit.app)
                                    } else {
                                        openExpandedFolder(qHit.folder)
                                    }
                                    return true
                                }
                            }
                            for ((rect, folder) in activeFolderExpandHits) {
                                if (rect.contains(x, contentY)) {
                                    openExpandedFolder(folder)
                                    return true
                                }
                            }
                            return true
                        }

                        if (idx in activeAppHits.indices) {
                            host.launchApp(activeAppHits[idx].app)
                            return true
                        }
                        if (wIdx in activeWidgetHits.indices) {
                            val widget = activeWidgetHits[wIdx].widget
                            if (isEditActive()) widgetsRenderer.onWidgetLongPress(widget)
                            else widgetsRenderer.onWidgetTap(widget)
                            return true
                        }
                        for (eHit in activeEmptyHits) {
                            if (eHit.rect.contains(x, contentY)) {
                                eHit.action()
                                return true
                            }
                        }
                        if (p == 0 && tempRect.contains(x, contentY)) {
                            weather.refreshIfStale(force = true) {
                                bindTimeAndCells()
                                invalidate()
                            }
                            return true
                        }
                        if (p == 0 && hintRect.contains(x, contentY)) {
                            if (!steps.hasAnyStepAccess() || !healthData.hasAllMainPermissions()) {
                                host.requestHealthPermissions()
                            } else if (!screenTime.hasAccess()) {
                                host.openUsageAccessSettings()
                            }
                            return true
                        }
                        if (p == 0) {
                            for (i in infoCellRects.indices) {
                                if (infoCellRects[i].contains(x, contentY)) {
                                    if (cells[i].onTap(host)) {
                                        invalidate()
                                    }
                                    return true
                                }
                            }
                        }
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun showFolderActionsMenu(folder: AppFolder) {
        val actions = ArrayList<Pair<String, () -> Unit>>()
        actions.add("Open ${folder.title}" to { openExpandedFolder(folder) })
        actions.add(
            "Rename folder" to {
                host.showInputOverlay(
                    title = "Rename ${folder.title}",
                    hint = folder.id,
                    initial = prefs.customFolderNames[folder.id] ?: folder.title,
                    numericOnly = false,
                    allowEmpty = true,
                ) { next ->
                    val map = prefs.customFolderNames.toMutableMap()
                    if (next.isBlank()) map.remove(folder.id) else map[folder.id] = next.trim()
                    prefs.customFolderNames = map
                    refreshData()
                }
            },
        )
        actions.add("App library settings" to { host.openAppLibrarySettings() })
        host.showActionOverlay(folder.title, actions)
    }

    private fun openExpandedMedia() {
        val overlay = RetroMediaOverlay(
            context = context,
            topInset = topInset,
            mediaState = mediaState,
            onDismiss = { host.dismissCustomOverlay() },
        )
        host.showCustomOverlay(overlay)
    }

    private fun openExpandedFolder(folder: AppFolder) {
        val overlay = RetroFolderOverlay(
            context = context,
            folder = folder,
            appRepo = appRepo,
            onLaunchApp = { app ->
                host.dismissCustomOverlay()
                host.launchApp(app)
            },
            onDismiss = { host.dismissCustomOverlay() },
        )
        host.showCustomOverlay(overlay)
    }

    private fun clearLongPress() {
        removeCallbacks(longPressRunnable)
        downAppIndex = -1
        downInfoCellIndex = -1
        downWidgetIndex = -1
        downFolder = null
    }

    private fun recycleTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }
}

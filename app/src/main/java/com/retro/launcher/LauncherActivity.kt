package com.retro.launcher

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.health.connect.HealthConnectManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.retro.launcher.core.PersonalWallpaper
import com.retro.launcher.core.BgExecutor
import com.retro.launcher.ui.settings.StylePreviewScreen
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.data.AppEntry
import com.retro.launcher.data.AppRepo
import com.retro.launcher.data.BatteryTracker
import com.retro.launcher.data.HealthData
import com.retro.launcher.data.MediaState
import com.retro.launcher.data.ScreenTime
import com.retro.launcher.data.StatusInfo
import com.retro.launcher.data.Steps
import com.retro.launcher.data.UsageInsights
import com.retro.launcher.data.Weather
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.OtherLauncher
import com.retro.launcher.ui.RetroActionOverlay
import com.retro.launcher.ui.RetroInputOverlay
import com.retro.launcher.ui.Screen
import com.retro.launcher.ui.StatusBarView
import com.retro.launcher.ui.drawer.DrawerScreen
import com.retro.launcher.ui.essentials.EssentialsScreen
import com.retro.launcher.ui.home.HomeScreen
import com.retro.launcher.ui.home.HomeWidgetsRenderer
import com.retro.launcher.ui.home.MonochromeLogos
import com.retro.launcher.ui.insights.InsightsScreen
import com.retro.launcher.ui.pager.PagerListener
import com.retro.launcher.ui.pager.PagerScreen
import com.retro.launcher.ui.settings.SettingsScreens
import kotlin.math.max

private const val PICK_WALLPAPER = 7401

/**
 * Single launcher Activity managing a lightweight Screen stack of Canvas Views.
 */
class LauncherActivity : Activity(), LauncherHost {

    private lateinit var prefs: Prefs
    private lateinit var appRepo: AppRepo
    private lateinit var weather: Weather
    private lateinit var healthData: HealthData
    private lateinit var steps: Steps
    private lateinit var screenTime: ScreenTime
    private lateinit var usageInsights: UsageInsights
    private lateinit var mediaState: MediaState
    private lateinit var statusInfo: StatusInfo
    private lateinit var notificationManager: NotificationManager

    private lateinit var rootContainer: FrameLayout
    private lateinit var screenContainer: FrameLayout
    private lateinit var statusBarView: StatusBarView
    private lateinit var homeScreen: HomeScreen
    private lateinit var drawerScreen: DrawerScreen
    private var insightsScreen: InsightsScreen? = null
    private var pagerScreen: PagerScreen? = null

    private val stack = ArrayList<Screen>()
    private var activeOverlay: View? = null
        set(value) {
            if (value != null && ::homeScreen.isInitialized) homeScreen.stopHands()
            field = value
        }

    private var topInsetPx = 0
    private var bottomInsetPx = 0

    private var visibleReceiversRegistered = false
    private var isResumedState = false
    private var leftPagerThisScreenSession = false
    private var screenOffReceiverRegistered = false

    private val backCallback = OnBackInvokedCallback {
        handleBack()
    }

    private val timeAndDndReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_TIME_TICK,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_DATE_CHANGED -> {
                    BatteryTracker.sampleSticky(this@LauncherActivity, prefs)
                    stack.lastOrNull()?.onTimeTick()
                }
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    syncPagerStateIfAtRoot()
                }
            }
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                leftPagerThisScreenSession = false
                unregisterScreenOffReceiver()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Fonts.init(this)
        prefs = Prefs(this)
        if (prefs.homeStyleId == PersonalWallpaper.style.id) {
            PersonalWallpaper.restore(applicationContext) { homeScreen.invalidate() }
        }
        Theme.initMetrics(this)
        Theme.apply(prefs)

        notificationManager = getSystemService(NotificationManager::class.java)
        appRepo = AppRepo(this, prefs)
        weather = Weather(this, prefs)
        healthData = HealthData(this)
        steps = Steps(this, prefs, healthData)
        screenTime = ScreenTime(this)
        usageInsights = UsageInsights(this, appRepo, prefs, steps, healthData)
        mediaState = MediaState(this)
        statusInfo = StatusInfo(this)

        if (android.os.Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
        }

        rootContainer = FrameLayout(this)
        screenContainer = FrameLayout(this)
        statusBarView = StatusBarView(this, this, statusInfo)
        rootContainer.addView(
            screenContainer,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        rootContainer.addView(
            statusBarView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        setContentView(rootContainer)

        homeScreen = HomeScreen(
            context = this,
            host = this,
            prefs = prefs,
            appRepo = appRepo,
            weather = weather,
            steps = steps,
            healthData = healthData,
            screenTime = screenTime,
            statusInfo = statusInfo,
            mediaState = mediaState,
            onOpenSettings = { openSettings() },
            onOpenDrawer = {
                drawerScreen.openBrowse()
                push(drawerScreen)
            },
            onOpenSearch = {
                drawerScreen.openSearch()
                push(drawerScreen)
            },
            onOpenEssentials = { page -> openEssentials(page) },
            onOpenWidgetsSettings = { push(SettingsScreens.widgets(this, this, prefs)) },
        )
        drawerScreen = DrawerScreen(this, this, prefs, appRepo)

        val firstLaunch = !prefs.essentialsInitialized && !prefs.setupSeen
        if (firstLaunch) {
            prefs.weatherEnabled = false
            prefs.themeId = "signal"
        }
        appRepo.loadIfNeeded()
        appRepo.setOnChangeListener {
            homeScreen.refreshData()
            if (stack.lastOrNull() === drawerScreen) {
                drawerScreen.refreshApps()
            }
        }

        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            val stableTop = insets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout(),
            ).top
            val navBot = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            val imeBot = insets.getInsets(WindowInsets.Type.ime()).bottom
            topInsetPx = stableTop
            bottomInsetPx = max(navBot, imeBot)

            val cutoutRect = insets.displayCutout?.boundingRectTop
            statusBarView.updateCutout(cutoutRect?.left ?: 0, cutoutRect?.right ?: 0, stableTop)
            val lp = statusBarView.layoutParams
            if (lp.height != stableTop) {
                lp.height = stableTop
                statusBarView.layoutParams = lp
            }

            for (s in stack) {
                s.onInsetsChanged(topInsetPx, bottomInsetPx)
            }
            insets
        }

        val initialRoot: Screen = if (shouldShowPager()) getOrCreatePager() else homeScreen
        setRootScreen(initialRoot)
        if (firstLaunch) {
            prefs.setupSeen = true
            applyThemeAndRefresh()
            push(SettingsScreens.welcome(this, this, prefs, appRepo))
        }
        applyWindowAppearance()
        applyNotificationBar()

        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            backCallback,
        )
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.hasCategory(Intent.CATEGORY_HOME) == true || intent?.action == Intent.ACTION_MAIN) {
            dismissOverlay()
            popToRoot()
            syncPagerStateIfAtRoot()
        }
    }

    override fun onStart() {
        super.onStart()
        appRepo.registerCallbacks()
        if (!visibleReceiversRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            }
            registerReceiver(timeAndDndReceiver, filter)
            visibleReceiversRegistered = true
        }
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
        BatteryTracker.sampleSticky(this, prefs)
        // Evaluate Follow Sun / palette on resume
        Theme.apply(prefs)
        applyWindowAppearance()
        applyNotificationBar()

        // If DND turned off externally while we were away, clear session leave flag
        if (!isDndActive()) {
            leftPagerThisScreenSession = false
            unregisterScreenOffReceiver()
        }

        syncPagerStateIfAtRoot()

        val top = stack.lastOrNull()
        top?.onThemeChanged()
        top?.onShow()

        if (top === homeScreen) {
            refreshHomeSourcesOnResume()
        }
    }

    override fun onPause() {
        super.onPause()
        isResumedState = false
        BatteryTracker.sampleSticky(this, prefs)
        dismissOverlay()
        steps.cancel()
        mediaState.stop()
        statusInfo.stop()
        stack.lastOrNull()?.onHide()
    }

    override fun onStop() {
        super.onStop()
        appRepo.unregisterCallbacks()
        if (visibleReceiversRegistered) {
            try {
                unregisterReceiver(timeAndDndReceiver)
            } catch (_: Exception) {
            }
            visibleReceiversRegistered = false
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            com.retro.launcher.core.Icons.clearCache()
            MonochromeLogos.clear()
            com.retro.launcher.core.HomeStyles.clearCache()
        }
    }

    override fun onDestroy() {
        mediaState.stop()
        statusInfo.stop()
        unregisterScreenOffReceiver()
        appRepo.setOnChangeListener(null)
        PagerListener.activeCallback = null
        PagerListener.statusCallback = null
        try {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backCallback)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun refreshHomeSourcesOnResume() {
        val metrics = !Theme.homeDesign.usesSignatureHeader
        val widgets = prefs.widgetPlacements
        if (metrics || widgets.any { it.type == "health" }) {
            healthData.refreshIfNeeded { homeScreen.onTimeTick() }
            steps.sampleOnResume { homeScreen.onTimeTick() }
        }
        if (metrics || widgets.any { it.type == "screen_time" }) {
            screenTime.refreshIfNeeded { homeScreen.onTimeTick() }
        }
        if (metrics || widgets.any { it.type == "weather" || it.type == "weather_detailed" }) {
            weather.refreshIfStale { homeScreen.onTimeTick() }
        }
        mediaState.start {
            homeScreen.invalidate()
            activeOverlay?.invalidate()
        }
    }

    private fun isDndActive(): Boolean {
        val filter = notificationManager.currentInterruptionFilter
        return filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private fun shouldShowPager(): Boolean =
        prefs.pagerEnabled && isDndActive() && !leftPagerThisScreenSession

    private fun getOrCreatePager(): PagerScreen =
        pagerScreen ?: PagerScreen(this, this, prefs).also { pagerScreen = it }

    private fun syncPagerStateIfAtRoot() {
        if (stack.size != 1) return
        val current = stack[0]
        val wantPager = shouldShowPager()
        if (wantPager && current !is PagerScreen) {
            setRootScreen(getOrCreatePager())
        } else if (!wantPager && current is PagerScreen) {
            setRootScreen(homeScreen)
            refreshHomeSourcesOnResume()
        }
    }

    private fun setRootScreen(screen: Screen) {
        if (screen !== homeScreen) mediaState.stop()
        stack.lastOrNull()?.onHide()
        stack.clear()
        screenContainer.removeAllViews()
        stack.add(screen)
        screenContainer.addView(
            screen.view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        applyWindowAppearance()
        screen.onInsetsChanged(topInsetPx, bottomInsetPx)
        screen.onThemeChanged()
        screen.onShow()
        if (screen === homeScreen && isResumedState) {
            refreshHomeSourcesOnResume()
        }
    }

    override fun push(screen: Screen) {
        dismissOverlay()
        if (stack.lastOrNull() === homeScreen) mediaState.stop()
        stack.lastOrNull()?.onHide()
        stack.add(screen)
        screenContainer.removeAllViews()
        screenContainer.addView(
            screen.view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        applyWindowAppearance()
        screen.onInsetsChanged(topInsetPx, bottomInsetPx)
        screen.onThemeChanged()
        if (prefs.motion && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            screen.view.alpha = 0.6f
            screen.view.translationY = Theme.dp(6f)
            screen.view.animate().alpha(1f).translationY(0f).setDuration(130).start()
        }
        screen.onShow()
    }

    override fun pop() {
        dismissOverlay()
        if (stack.size <= 1) return
        val removed = stack.removeAt(stack.lastIndex)
        removed.onHide()
        screenContainer.removeAllViews()
        val top = stack.last()
        screenContainer.addView(
            top.view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        applyWindowAppearance()
        top.onInsetsChanged(topInsetPx, bottomInsetPx)
        top.onThemeChanged()
        top.onShow()
        if (top === homeScreen) {
            refreshHomeSourcesOnResume()
        }
    }

    override fun popToRoot() {
        dismissOverlay()
        while (stack.size > 1) {
            stack.removeAt(stack.lastIndex).onHide()
        }
        val root = stack.firstOrNull() ?: homeScreen
        screenContainer.removeAllViews()
        screenContainer.addView(
            root.view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        applyWindowAppearance()
        root.onInsetsChanged(topInsetPx, bottomInsetPx)
        root.onThemeChanged()
        root.onShow()
        if (root === homeScreen && isResumedState) {
            refreshHomeSourcesOnResume()
        }
    }

    @Deprecated("Fallback for devices dispatching legacy Back events")
    override fun onBackPressed() = handleBack()

    private fun handleBack() {
        if (activeOverlay != null) {
            dismissOverlay()
            return
        }
        val top = stack.lastOrNull() ?: return
        if (top.onBack()) return
        if (stack.size > 1) pop()
    }

    override fun applyThemeAndRefresh() {
        Theme.apply(prefs)
        MonochromeLogos.clear()
        applyWindowAppearance()
        for (s in stack) {
            s.onThemeChanged()
        }
        activeOverlay?.invalidate()
    }

    private fun applyWindowAppearance() {
        val top = stack.lastOrNull()
        val isPager = top is PagerScreen
        val bg = if (isPager) Theme.pagerBg else Theme.bg
        window.setBackgroundDrawable(ColorDrawable(bg))
        rootContainer.setBackgroundColor(bg)
        statusBarView.setPagerMode(isPager)
        statusBarView.invalidate()

        val controller = window.insetsController ?: return
        val lightBars = if (!isPager && Theme.isLight) {
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        } else {
            0
        }
        controller.setSystemBarsAppearance(
            lightBars,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
        )
    }

    override fun applyNotificationBar() {
        val controller = window.insetsController ?: return
        controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (prefs.notificationBarShown) {
            controller.show(WindowInsets.Type.statusBars())
        } else {
            controller.hide(WindowInsets.Type.statusBars())
        }
        syncCustomStatusBar()
    }

    private fun syncCustomStatusBar() {
        val showCustom = !prefs.notificationBarShown
        statusBarView.visibility = if (showCustom) View.VISIBLE else View.GONE
        val needStatus = showCustom || prefs.showPhoneTemp || HomeWidgetsRenderer.hasBatteryOrAlarm(prefs.widgetPlacements)
        if (needStatus && isResumedState) {
            statusInfo.start {
                if (showCustom) statusBarView.invalidate()
                if (stack.lastOrNull() === homeScreen) homeScreen.invalidate()
            }
        } else {
            statusInfo.stop()
        }
    }

    override fun syncHomeStatusListeners() {
        syncCustomStatusBar()
        homeScreen.refreshData()
    }

    override fun openAppLibrarySettings() {
        push(SettingsScreens.appLibrary(this, this, prefs, appRepo))
    }

    override fun launchApp(app: AppEntry) {
        appRepo.launch(app)
    }

    override fun openAppInfo(app: AppEntry) {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", app.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        } catch (_: Exception) {
        }
    }

    override fun requestActivityRecognitionPermission() {
        if (checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED) return
        prefs.askedActivityPerm = true
        requestPermissions(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), REQ_ACTIVITY)
    }

    override fun requestBluetoothPermission() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            return
        }
        requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQ_BLUETOOTH)
    }

    override fun requestHandCamera() {
        if (prefs.handButtonEnabled && stack.lastOrNull() === homeScreen) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_HAND)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_HAND) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                if (stack.lastOrNull() === homeScreen && activeOverlay == null) homeScreen.onCameraGranted()
            } else {
                android.widget.Toast.makeText(this, "Camera access is off. Enable it in App info to use HAND.", android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        if (requestCode == REQ_ACTIVITY || requestCode == REQ_HEALTH) {
            healthData.invalidateCache()
            healthData.refreshIfNeeded(force = true) {
                homeScreen.refreshData()
                insightsScreen?.reloadData()
            }
            steps.sampleOnResume {
                homeScreen.refreshData()
            }
        } else if (requestCode == REQ_BLUETOOTH && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            statusInfo.refreshSnapshot()
        }
    }

    override fun openInsights() {
        val screen = insightsScreen ?: InsightsScreen(this, this, usageInsights, prefs).also { insightsScreen = it }
        push(screen)
    }

    override fun hasHealthPermission(): Boolean = healthData.hasAnyPermission()

    override fun requestHealthPermissions() {
        val toRequest = ArrayList<String>()
        if (checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            toRequest.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        toRequest.addAll(healthData.missingPermissions())
        if (toRequest.isNotEmpty()) {
            val allHealthOnlyAlreadyDenied = healthData.missingPermissions().isNotEmpty() &&
                healthData.missingPermissions().none { shouldShowRequestPermissionRationale(it) }
            try {
                requestPermissions(toRequest.toTypedArray(), REQ_HEALTH)
            } catch (_: Exception) {
                openHealthConnectPermissions()
                return
            }
            if (allHealthOnlyAlreadyDenied && prefs.askedActivityPerm) {
                // Also offer direct Health Connect permissions screen if OS suppresses runtime dialog
                rootContainer.postDelayed({
                    if (!healthData.hasAllMainPermissions() && isResumedState) {
                        openHealthConnectPermissions()
                    }
                }, 400L)
            }
            prefs.askedActivityPerm = true
        } else {
            openHealthConnectPermissions()
        }
    }

    private fun openHealthConnectPermissions() {
        try {
            startActivity(
                Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS)
                    .putExtra(Intent.EXTRA_PACKAGE_NAME, packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
            try {
                startActivity(Intent("android.health.connect.action.HEALTH_HOME_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }

    override fun openHealthApp() {
        val intent = healthData.buildLaunchHealthIntent(appRepo.allAppsSorted()) ?: return
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (_: Exception) {
            openHealthConnectPermissions()
        }
    }

    override fun openUsageAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }

    override fun openDndSettings() {
        val candidates = listOf(
            "android.settings.ZEN_MODE_SETTINGS",
            Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,
            Settings.ACTION_SOUND_SETTINGS,
        )
        for (action in candidates) {
            try {
                startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }

    override fun openNotificationListenerSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    override fun isNotificationListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(this, PagerListener::class.java).flattenToString()
        val meShort = ComponentName(this, PagerListener::class.java).flattenToShortString()
        return flat.split(':').any { it == me || it == meShort }
    }

    private fun homeIntent(): Intent =
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    override fun isDefaultLauncher(): Boolean {
        val rm = getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            return rm.isRoleHeld(RoleManager.ROLE_HOME)
        }
        val res = packageManager.resolveActivity(
            homeIntent(),
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        )
        return res?.activityInfo?.packageName == packageName
    }

    override fun currentDefaultLauncherLabel(): String {
        if (isDefaultLauncher()) return "GDRetro"
        val res = packageManager.resolveActivity(
            homeIntent(),
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        )
        val pkg = res?.activityInfo?.packageName ?: return "Not set"
        if (pkg == "android" || pkg == "com.android.internal.app") return "Not set"
        return res.loadLabel(packageManager)?.toString()?.trim().orEmpty().ifEmpty { "System" }
    }

    override fun otherLaunchers(): List<OtherLauncher> {
        val infos = packageManager.queryIntentActivities(
            homeIntent(),
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        )
        val out = ArrayList<OtherLauncher>()
        val seen = HashSet<String>()
        for (info in infos) {
            val ai = info.activityInfo ?: continue
            if (ai.packageName == packageName || ai.packageName == "com.android.settings") continue
            val comp = ComponentName(ai.packageName, ai.name)
            val key = comp.flattenToString()
            if (!seen.add(key)) continue
            val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty().ifEmpty { ai.packageName }
            out.add(OtherLauncher(label, comp))
        }
        out.sortWith(compareBy({ it.component.packageName != "com.sec.android.app.launcher" }, { it.label }))
        return out
    }

    override fun requestDefaultLauncher() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_HOME_ROLE)
                return
            } catch (_: Exception) {
            }
        }
        openDefaultHomeSettings()
    }

    @Suppress("DEPRECATION")
    override fun pickWallpaper() {
        val intent = Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*")
        try {
            startActivityForResult(intent, PICK_WALLPAPER)
        } catch (_: android.content.ActivityNotFoundException) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*"), PICK_WALLPAPER)
        }
    }

    private fun message(text: String) {
        android.widget.Toast.makeText(applicationContext, text, android.widget.Toast.LENGTH_LONG).show()
    }

    override fun pickSetup(export: Boolean) {
        val action = if (export) Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT
        val document = Intent(action).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(if (export) "application/octet-stream" else "*/*")
        if (export) document.putExtra(Intent.EXTRA_TITLE, "GDRetro-${java.time.LocalDate.now()}.retro")
        try {
            startActivityForResult(document, if (export) REQ_EXPORT else REQ_IMPORT)
        } catch (_: android.content.ActivityNotFoundException) {
            message("No system file picker available")
        }
    }

    private fun transferSetup(uri: Uri, export: Boolean) {
        BgExecutor.execute {
            try {
                if (export) {
                    requireNotNull(contentResolver.openOutputStream(uri, "wt")).buffered().use {
                        prefs.exportSetup(it, applicationContext)
                    }
                    BgExecutor.postMain { message("Setup saved") }
                } else {
                    val snapshot = requireNotNull(contentResolver.openInputStream(uri)).buffered().use {
                        com.retro.launcher.core.LauncherBackup.read(it)
                    }
                    val photo = snapshot.photo?.let { PersonalWallpaper.unpack(it) }
                    BgExecutor.postMain {
                        if (isFinishing || isDestroyed || !isResumedState) return@postMain
                        showActionOverlay("Replace current setup?", listOf(
                            "Cancel" to { },
                            "Restore settings and shortcuts" to {
                                fun applySettings() {
                                    BgExecutor.execute {
                                        val restored = runCatching { prefs.importSetup(snapshot.values) }.isSuccess
                                        BgExecutor.postMain {
                                            if (!restored) message("Could not save settings")
                                            else if (!isDestroyed && !isFinishing) {
                                                com.retro.launcher.core.HomeStyles.clearCache()
                                                message("Setup restored")
                                                recreate()
                                            }
                                        }
                                    }
                                }
                                if (photo == null) applySettings()
                                else PersonalWallpaper.save(applicationContext, photo) { ok ->
                                    if (ok) applySettings() else message("Could not save wallpaper")
                                }
                            },
                        ))
                    }
                }
            } catch (_: Exception) {
                BgExecutor.postMain { message(if (export) "Could not save setup" else "Invalid or unreadable GDRetro backup") }
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_EXPORT || requestCode == REQ_IMPORT) {
            if (resultCode == RESULT_OK) data?.data?.let { transferSetup(it, requestCode == REQ_EXPORT) }
            return
        }
        if (requestCode == PICK_WALLPAPER) {
            if (resultCode != RESULT_OK) return
            val uri = data?.data ?: return
            val origin = stack.lastOrNull()
            BgExecutor.execute {
                val photo = runCatching { PersonalWallpaper.decode(applicationContext, uri) }.getOrNull()
                runOnUiThread {
                    if (isDestroyed || isFinishing || origin !== stack.lastOrNull()) return@runOnUiThread
                    if (photo == null) {
                        android.widget.Toast.makeText(this, "Could not open photo", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        push(StylePreviewScreen(this, this, prefs, PersonalWallpaper.style, photo))
                    }
                }
            }
            return
        }
        if (requestCode == REQ_HOME_ROLE) {
            homeScreen.refreshData()
            stack.lastOrNull()?.onShow()
        }
    }

    override fun openDefaultHomeSettings() {
        val candidates = listOf(
            Settings.ACTION_HOME_SETTINGS,
            Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
            Settings.ACTION_SETTINGS,
        )
        for (action in candidates) {
            try {
                startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }

    override fun launchHomeComponent(component: ComponentName) {
        try {
            startActivity(
                homeIntent().apply {
                    this.component = component
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                },
            )
        } catch (_: Exception) {
            openDefaultHomeSettings()
        }
    }

    override fun leavePagerForSession() {
        leftPagerThisScreenSession = true
        registerScreenOffReceiver()
        setRootScreen(homeScreen)
        applyWindowAppearance()
        refreshHomeSourcesOnResume()
    }

    override fun drawWidgetPreview(
        canvas: android.graphics.Canvas,
        widget: com.retro.launcher.core.WidgetPlacement,
        rect: android.graphics.RectF,
        nowMillis: Long,
    ) {
        homeScreen.drawWidgetPreview(canvas, widget, rect, nowMillis)
    }

    private fun registerScreenOffReceiver() {
        if (screenOffReceiverRegistered) return
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        screenOffReceiverRegistered = true
    }

    private fun unregisterScreenOffReceiver() {
        if (!screenOffReceiverRegistered) return
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Exception) {
        }
        screenOffReceiverRegistered = false
    }

    override fun showInputOverlay(
        title: String,
        hint: String,
        initial: String,
        numericOnly: Boolean,
        allowEmpty: Boolean,
        onConfirm: (String) -> Unit,
    ) {
        dismissOverlay()
        val overlay = RetroInputOverlay(
            context = this,
            title = title,
            hint = hint,
            initial = initial,
            numericOnly = numericOnly,
            allowEmpty = allowEmpty,
            onConfirm = { v ->
                dismissOverlay()
                onConfirm(v)
                stack.lastOrNull()?.onShow()
            },
            onCancel = { dismissOverlay() },
        )
        activeOverlay = overlay
        rootContainer.addView(
            overlay,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
    }

    override fun showActionOverlay(title: String, items: List<Pair<String, () -> Unit>>) {
        dismissOverlay()
        val overlay = RetroActionOverlay(
            context = this,
            title = title,
            items = items,
            onDismiss = { dismissOverlay() },
        )
        activeOverlay = overlay
        rootContainer.addView(
            overlay,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
    }

    private fun dismissOverlay() {
        val ov = activeOverlay ?: return
        activeOverlay = null
        rootContainer.removeView(ov)
    }

    override fun showCustomOverlay(view: View) {
        dismissOverlay()
        activeOverlay = view
        rootContainer.addView(
            view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
    }

    override fun dismissCustomOverlay() {
        dismissOverlay()
    }

    private fun openSettings() {
        push(
            SettingsScreens.main(
                context = this,
                host = this,
                prefs = prefs,
                appRepo = appRepo,
                onOpenEssentials = { page -> openEssentials(page) },
                onWeatherChanged = {
                    weather.refreshIfStale(force = true) {
                        homeScreen.refreshData()
                    }
                },
            ),
        )
    }

    private fun openEssentials(page: Int = 0) {
        push(EssentialsScreen(this, this, appRepo, targetPage = page))
    }

    companion object {
        private const val REQ_EXPORT = 7402
        private const val REQ_IMPORT = 7403
        private const val REQ_ACTIVITY = 101
        private const val REQ_HOME_ROLE = 102
        private const val REQ_BLUETOOTH = 103
        private const val REQ_HEALTH = 104
        private const val REQ_HAND = 105
    }
}

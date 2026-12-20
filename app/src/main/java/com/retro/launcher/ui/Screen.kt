package com.retro.launcher.ui

import android.content.ComponentName
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import com.retro.launcher.core.WidgetPlacement
import com.retro.launcher.data.AppEntry

data class OtherLauncher(
    val label: String,
    val component: ComponentName,
)

interface Screen {
    val view: View
    fun onShow() {}
    fun onHide() {}
    fun onBack(): Boolean = false
    fun onInsetsChanged(topPx: Int, bottomPx: Int) {}
    fun onTimeTick() {}
    fun onThemeChanged() {}
}

interface LauncherHost {
    fun pickSetup(export: Boolean)
    fun pickWallpaper()
    fun push(screen: Screen)
    fun pop()
    fun popToRoot()
    fun applyThemeAndRefresh()
    fun applyNotificationBar()
    fun launchApp(app: AppEntry)
    fun openAppInfo(app: AppEntry)
    fun requestActivityRecognitionPermission()
    fun requestHandCamera()
    fun requestBluetoothPermission()
    fun openUsageAccessSettings()
    fun openDndSettings()
    fun openNotificationListenerSettings()
    fun isNotificationListenerEnabled(): Boolean
    fun openInsights()
    fun hasHealthPermission(): Boolean
    fun requestHealthPermissions()
    fun openHealthApp()
    fun isDefaultLauncher(): Boolean
    fun currentDefaultLauncherLabel(): String
    fun otherLaunchers(): List<OtherLauncher>
    fun requestDefaultLauncher()
    fun openDefaultHomeSettings()
    fun launchHomeComponent(component: ComponentName)
    fun leavePagerForSession()
    fun drawWidgetPreview(canvas: Canvas, widget: WidgetPlacement, rect: RectF, nowMillis: Long)
    fun showInputOverlay(
        title: String,
        hint: String,
        initial: String,
        numericOnly: Boolean = false,
        allowEmpty: Boolean = true,
        onConfirm: (String) -> Unit,
    )

    fun showActionOverlay(
        title: String,
        items: List<Pair<String, () -> Unit>>,
    )

    fun showCustomOverlay(view: View)
    fun dismissCustomOverlay()
    fun syncHomeStatusListeners()
    fun openAppLibrarySettings()
}

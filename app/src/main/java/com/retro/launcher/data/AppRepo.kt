package com.retro.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.view.KeyEvent
import com.retro.launcher.core.Prefs

data class AppEntry(
    val key: String, // "packageName/className"
    val packageName: String,
    val className: String,
    val component: ComponentName,
    val user: UserHandle,
    val rawLabel: String,
    val displayLabel: String,
)

/**
 * In-memory cache of launchable apps loaded via LauncherApps + <queries>.
 * Rebuilt only when packages are added/removed/changed while visible.
 */
class AppRepo(
    private val context: Context,
    private val prefs: Prefs,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val ownPackage = context.packageName

    private var allApps: List<AppEntry> = emptyList()
    private var byKey: Map<String, AppEntry> = emptyMap()
    private var loaded = false
    private var callbackRegistered = false
    private var onChangeListener: (() -> Unit)? = null

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = rebuildAndNotify()
        override fun onPackageAdded(packageName: String, user: UserHandle) = rebuildAndNotify()
        override fun onPackageChanged(packageName: String, user: UserHandle) = rebuildAndNotify()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            rebuildAndNotify()

        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            rebuildAndNotify()
    }

    fun setOnChangeListener(listener: (() -> Unit)?) {
        onChangeListener = listener
    }

    fun registerCallbacks() {
        if (!callbackRegistered && launcherApps != null) {
            launcherApps.registerCallback(callback)
            callbackRegistered = true
        }
    }

    fun unregisterCallbacks() {
        if (callbackRegistered && launcherApps != null) {
            try {
                launcherApps.unregisterCallback(callback)
            } catch (_: Exception) {
            }
            callbackRegistered = false
        }
    }

    fun loadIfNeeded() {
        if (!loaded) reload()
    }

    fun reload() {
        val raw = ArrayList<LauncherActivityInfo>()
        val la = launcherApps
        if (la != null) {
            val profiles = try {
                la.profiles
            } catch (_: Exception) {
                listOf(Process.myUserHandle())
            }
            for (user in profiles) {
                try {
                    raw.addAll(la.getActivityList(null, user))
                } catch (_: Exception) {
                }
            }
        }
        val renamed = prefs.renamedApps
        val list = ArrayList<AppEntry>(raw.size)
        val map = HashMap<String, AppEntry>(raw.size)
        for (info in raw) {
            val comp = info.componentName
            if (comp.packageName == ownPackage) continue
            val key = "${comp.packageName}/${comp.className}"
            if (map.containsKey(key)) continue
            val rawLabel = info.label?.toString()?.trim().orEmpty().ifEmpty { comp.packageName }
            val custom = renamed[key]?.trim()
            val display = if (!custom.isNullOrEmpty()) custom else rawLabel
            val entry = AppEntry(
                key = key,
                packageName = comp.packageName,
                className = comp.className,
                component = comp,
                user = info.user,
                rawLabel = rawLabel,
                displayLabel = display,
            )
            list.add(entry)
            map[key] = entry
        }
        list.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayLabel })
        allApps = list
        byKey = map
        loaded = true

        if (!prefs.essentialsInitialized) {
            initDefaultEssentials()
        }
        if (!prefs.drawShortcutsInit) {
            initDefaultDrawShortcuts()
        }
    }

    private fun initDefaultDrawShortcuts() {
        val map = LinkedHashMap<String, String>()
        val phoneApp = allApps.firstOrNull {
            val p = it.packageName.lowercase()
            "dialer" in p || "incallui" in p || "telecom" in p ||
                it.rawLabel.equals("Phone", true) || it.rawLabel.equals("Calls", true)
        }
        map["P"] = phoneApp?.key ?: DIAL_SENTINEL

        allApps.firstOrNull {
            "whatsapp" in it.packageName.lowercase() || it.rawLabel.contains("whatsapp", true)
        }?.let { map["W"] = it.key }

        allApps.firstOrNull {
            "camera" in it.packageName.lowercase() || it.rawLabel.equals("Camera", true)
        }?.let { map["C"] = it.key }

        allApps.firstOrNull {
            "instagram" in it.packageName.lowercase() || it.rawLabel.contains("instagram", true)
        }?.let { map["I"] = it.key }

        prefs.drawShortcuts = map
        prefs.drawShortcutsInit = true
    }

    fun findByKey(key: String?): AppEntry? {
        if (key.isNullOrBlank()) return null
        loadIfNeeded()
        return byKey[key]
    }

    private var torchEnabled = false

    fun drawShortcutLabel(letter: String): String {
        val key = prefs.drawShortcuts[letter.uppercase()] ?: return "Unassigned"
        DrawActionCatalog.displayLabel(key)?.let { return it }
        return findByKey(key)?.displayLabel ?: "Unassigned"
    }

    fun launchDrawShortcut(
        letter: String,
        onOpenSearch: () -> Unit = {},
        onOpenDrawer: () -> Unit = {},
        onOpenInsights: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
    ): String? {
        loadIfNeeded()
        val key = prefs.drawShortcuts[letter.uppercase()] ?: return null
        return when {
            key == DIAL_SENTINEL -> if (launchDialer()) "Phone" else null
            key == DrawActionCatalog.FLASHLIGHT -> if (toggleFlashlight()) (if (torchEnabled) "Torch ON" else "Torch OFF") else null
            key == DrawActionCatalog.SEARCH -> {
                onOpenSearch()
                "Search"
            }
            key == DrawActionCatalog.DRAWER -> {
                onOpenDrawer()
                "Apps"
            }
            key == DrawActionCatalog.INSIGHTS -> {
                onOpenInsights()
                "Insights"
            }
            key == DrawActionCatalog.SETTINGS -> {
                onOpenSettings()
                "Settings"
            }
            key == DrawActionCatalog.MEDIA_PLAY_PAUSE -> if (dispatchMediaPlayPause()) "Play / Pause" else null
            key == DrawActionCatalog.QUICK_CAMERA -> if (launchIntentSafe(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) "Camera" else null
            key == DrawActionCatalog.ALARMS -> if (launchIntentSafe(Intent(AlarmClock.ACTION_SHOW_ALARMS))) "Alarms" else null
            key.startsWith(DrawActionCatalog.SPEED_DIAL_PREFIX) -> {
                val num = key.removePrefix(DrawActionCatalog.SPEED_DIAL_PREFIX).trim()
                if (num.isNotEmpty() && launchIntentSafe(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")))) {
                    "Dial $num"
                } else null
            }
            key.startsWith(DrawActionCatalog.URL_PREFIX) -> {
                val url = key.removePrefix(DrawActionCatalog.URL_PREFIX).trim()
                if (url.isNotEmpty() && launchIntentSafe(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) {
                    DrawActionCatalog.shortUrlLabel(url)
                } else null
            }
            else -> {
                val app = byKey[key] ?: return null
                if (launch(app)) app.displayLabel else null
            }
        }
    }

    private fun launchIntentSafe(intent: Intent): Boolean = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    private fun toggleFlashlight(): Boolean {
        val cm = context.getSystemService(CameraManager::class.java) ?: return false
        return try {
            val camId = cm.cameraIdList.firstOrNull { id ->
                val ch = cm.getCameraCharacteristics(id)
                val hasFlash = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facingBack = ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && facingBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            torchEnabled = !torchEnabled
            cm.setTorchMode(camId, torchEnabled)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun dispatchMediaPlayPause(): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        return try {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchDialer(): Boolean = try {
        val intent = Intent(Intent.ACTION_DIAL).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    private fun rebuildAndNotify() {
        reload()
        onChangeListener?.invoke()
    }

    private fun initDefaultEssentials() {
        val matchers: List<(AppEntry) -> Boolean> = listOf(
            { it.packageName == "com.android.vending" || it.rawLabel.equals("Play Store", true) },
            { "clock" in it.packageName.lowercase() || it.rawLabel.equals("Clock", true) },
            { it.packageName == "com.android.settings" || it.rawLabel.equals("Settings", true) },
            { "shealth" in it.packageName.lowercase() || "health" in it.packageName.lowercase() },
            { "chatgpt" in it.packageName.lowercase() || "openai" in it.packageName.lowercase() },
            { "bhim" in it.packageName.lowercase() || it.rawLabel.equals("BHIM", true) },
            { "docs" in it.packageName.lowercase() || it.rawLabel.equals("Docs", true) },
            { "insights" in it.rawLabel.lowercase() },
            { it.packageName == "com.google.android.gm" || it.rawLabel.equals("Gmail", true) },
            { "zoho" in it.packageName.lowercase() && "mail" in it.packageName.lowercase() },
            { "calculator" in it.packageName.lowercase() || "calc" in it.packageName.lowercase() },
            { "calendar" in it.packageName.lowercase() || it.rawLabel.equals("Calendar", true) },
            { "youtube.music" in it.packageName.lowercase() || it.rawLabel.equals("YT Music", true) },
            { "sbrowser" in it.packageName.lowercase() || "chrome" in it.packageName.lowercase() || "browser" in it.packageName.lowercase() },
            { "gallery" in it.packageName.lowercase() || "photos" in it.packageName.lowercase() },
            { "camera" in it.packageName.lowercase() || it.rawLabel.equals("Camera", true) },
        )
        val picked = LinkedHashSet<String>()
        for (pred in matchers) {
            val found = allApps.firstOrNull { it.key !in picked && pred(it) }
            if (found != null) picked.add(found.key)
            if (picked.size >= 16) break
        }
        if (picked.size < 16) {
            for (app in allApps) {
                if (app.key !in picked) picked.add(app.key)
                if (picked.size >= 16) break
            }
        }
        prefs.essentials = picked.toList()
        prefs.essentialsInitialized = true
    }

    fun allAppsSorted(): List<AppEntry> {
        loadIfNeeded()
        return allApps
    }

    fun appsForPage(page: Int): List<AppEntry> {
        loadIfNeeded()
        val keys = if (page <= 0) prefs.essentials else prefs.extraHomeApps(page)
        val out = ArrayList<AppEntry>(keys.size.coerceAtMost(MAX_ESSENTIALS))
        for (k in keys) {
            val entry = byKey[k] ?: continue
            out.add(entry)
            if (out.size >= MAX_ESSENTIALS) break
        }
        return out
    }

    fun otherAppsForPage(page: Int): List<AppEntry> {
        loadIfNeeded()
        val tabCount = if (prefs.multiPageEnabled) prefs.homePageCount else 1
        val assigned = HomeTabFilter.assignedKeys(tabCount, page) { prefs.extraHomeApps(it) }
        return allApps.filter { it.key !in assigned }
    }

    fun addAppToPage(page: Int, key: String): Boolean {
        val current = (if (page <= 0) prefs.essentials else prefs.extraHomeApps(page)).toMutableList()
        if (key in current) return true
        if (current.size >= MAX_ESSENTIALS) return false
        current.add(key)
        prefs.setExtraHomeApps(page, current)
        return true
    }

    fun removeAppFromPage(page: Int, key: String) {
        val current = (if (page <= 0) prefs.essentials else prefs.extraHomeApps(page)).toMutableList()
        if (current.remove(key)) {
            prefs.setExtraHomeApps(page, current)
        }
    }

    fun setPageAppsOrder(page: Int, keys: List<String>) {
        prefs.setExtraHomeApps(page, keys.take(MAX_ESSENTIALS))
    }

    fun sortPageAppsAlpha(page: Int) {
        loadIfNeeded()
        val sorted = appsForPage(page).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayLabel })
        prefs.setExtraHomeApps(page, sorted.map { it.key })
    }

    fun essentialsApps(): List<AppEntry> = appsForPage(0)

    fun nonEssentialApps(): List<AppEntry> = otherAppsForPage(0)

    fun drawerApps(query: String): List<AppEntry> {
        loadIfNeeded()
        val q = query.trim()
        if (q.isEmpty()) {
            val hidden = prefs.hiddenApps
            return if (hidden.isEmpty()) allApps else allApps.filter { it.key !in hidden }
        }
        return allApps.filter { it.displayLabel.contains(q, ignoreCase = true) }
    }

    fun totalLaunchableCount(): Int {
        loadIfNeeded()
        return allApps.size
    }

    fun hiddenCount(): Int {
        loadIfNeeded()
        val hidden = prefs.hiddenApps
        return allApps.count { it.key in hidden }
    }

    fun renamedCount(): Int {
        loadIfNeeded()
        val renamed = prefs.renamedApps
        return allApps.count { !renamed[it.key].isNullOrBlank() }
    }

    fun addEssential(key: String): Boolean {
        val current = prefs.essentials.toMutableList()
        if (key in current) return true
        if (current.size >= MAX_ESSENTIALS) return false
        current.add(key)
        prefs.essentials = current
        return true
    }

    fun removeEssential(key: String) {
        val current = prefs.essentials.toMutableList()
        if (current.remove(key)) {
            prefs.essentials = current
        }
    }

    fun setEssentialsOrder(keys: List<String>) {
        prefs.essentials = keys.take(MAX_ESSENTIALS)
    }

    fun sortEssentialsAlpha() {
        loadIfNeeded()
        val sorted = essentialsApps().sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayLabel })
        prefs.essentials = sorted.map { it.key }
    }

    fun isHidden(key: String): Boolean = key in prefs.hiddenApps

    fun setHidden(key: String, hide: Boolean) {
        val next = prefs.hiddenApps.toMutableSet()
        if (hide) next.add(key) else next.remove(key)
        prefs.hiddenApps = next
    }

    fun customName(key: String): String? = prefs.renamedApps[key]

    fun setRenamed(key: String, customName: String?) {
        val next = prefs.renamedApps.toMutableMap()
        val trimmed = customName?.trim().orEmpty()
        if (trimmed.isEmpty()) next.remove(key) else next[key] = trimmed
        prefs.renamedApps = next
        reload()
    }

    fun iconOverride(key: String): String? = prefs.iconOverrides[key]

    fun setIconOverride(key: String, iconId: String?) {
        val next = prefs.iconOverrides.toMutableMap()
        if (iconId.isNullOrEmpty() || iconId == "auto") next.remove(key) else next[key] = iconId
        prefs.iconOverrides = next
    }

    fun launch(app: AppEntry): Boolean {
        val la = launcherApps
        if (la != null) {
            try {
                la.startMainActivity(app.component, app.user, null, null)
                return true
            } catch (_: Exception) {
            }
        }
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = app.component
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val MAX_ESSENTIALS = 32
        const val DIAL_SENTINEL = "ACTION_DIAL"
    }
}

data class DrawCustomActionSpec(
    val id: String,
    val title: String,
    val subtitle: String,
)

/** Pure Kotlin catalog and codec for custom actions bound to drawn letters or shapes. */
object DrawActionCatalog {
    const val DIAL = AppRepo.DIAL_SENTINEL
    const val FLASHLIGHT = "ACTION_CUSTOM:FLASHLIGHT"
    const val SEARCH = "ACTION_CUSTOM:SEARCH"
    const val DRAWER = "ACTION_CUSTOM:DRAWER"
    const val INSIGHTS = "ACTION_CUSTOM:INSIGHTS"
    const val SETTINGS = "ACTION_CUSTOM:SETTINGS"
    const val MEDIA_PLAY_PAUSE = "ACTION_CUSTOM:MEDIA_PLAY_PAUSE"
    const val QUICK_CAMERA = "ACTION_CUSTOM:QUICK_CAMERA"
    const val ALARMS = "ACTION_CUSTOM:ALARMS"
    const val SPEED_DIAL_PREFIX = "ACTION_CUSTOM:SPEED_DIAL:"
    const val URL_PREFIX = "ACTION_CUSTOM:URL:"

    val PRESETS: List<DrawCustomActionSpec> = listOf(
        DrawCustomActionSpec(DIAL, "Phone (Dialer)", "Opens system calls dialer without Home icon"),
        DrawCustomActionSpec(FLASHLIGHT, "Toggle Flashlight", "Turns rear camera torch ON / OFF"),
        DrawCustomActionSpec(SEARCH, "Open Home Search", "Launches app & file search bar"),
        DrawCustomActionSpec(DRAWER, "Open Apps Drawer", "Jumps straight into all apps drawer"),
        DrawCustomActionSpec(INSIGHTS, "Open Insights", "Opens usage, battery & notifications screen"),
        DrawCustomActionSpec(SETTINGS, "Open GDRetro Settings", "Opens launcher settings"),
        DrawCustomActionSpec(MEDIA_PLAY_PAUSE, "Play / Pause Media", "Toggles active audio or music playback"),
        DrawCustomActionSpec(QUICK_CAMERA, "Quick Camera Shutter", "Opens camera directly in photo mode"),
        DrawCustomActionSpec(ALARMS, "Alarms & Timer", "Opens system alarms screen"),
    )

    fun makeSpeedDial(rawPhone: String): String {
        val cleaned = rawPhone.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        return if (cleaned.isEmpty()) DIAL else "$SPEED_DIAL_PREFIX$cleaned"
    }

    fun makeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return "$URL_PREFIX$withScheme"
    }

    fun shortUrlLabel(url: String): String {
        val stripped = url.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        val host = stripped.substringBefore('/').ifEmpty { stripped }
        return "Web: $host"
    }

    fun displayLabel(value: String?): String? {
        if (value.isNullOrBlank()) return null
        PRESETS.firstOrNull { it.id == value }?.let { return it.title }
        if (value.startsWith(SPEED_DIAL_PREFIX)) {
            val num = value.removePrefix(SPEED_DIAL_PREFIX)
            return if (num.isEmpty()) "Phone (Dialer)" else "Dial $num"
        }
        if (value.startsWith(URL_PREFIX)) {
            val url = value.removePrefix(URL_PREFIX)
            return if (url.isEmpty()) "Web link" else shortUrlLabel(url)
        }
        return null
    }
}

/** Pure helper determining which app keys are already assigned across active Home tabs. */
object HomeTabFilter {
    fun assignedKeys(tabCount: Int, targetPage: Int, keysForPage: (Int) -> List<String>): Set<String> {
        val assigned = HashSet<String>()
        val count = tabCount.coerceAtLeast(1)
        for (p in 0 until count) {
            assigned.addAll(keysForPage(p))
        }
        if (targetPage !in 0 until count) {
            assigned.addAll(keysForPage(targetPage))
        }
        return assigned
    }
}

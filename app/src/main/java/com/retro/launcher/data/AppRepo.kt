package com.retro.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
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

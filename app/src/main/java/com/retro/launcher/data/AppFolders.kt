package com.retro.launcher.data

import android.content.Context
import android.content.pm.ApplicationInfo
import com.retro.launcher.core.Prefs
import java.util.Locale

data class AppFolder(
    val id: String,
    val title: String,
    val apps: List<AppEntry>,
)

/**
 * Pure categorization and customizable App Library folder builder.
 */
object AppFolders {

    val DEFAULT_CATEGORIES = listOf(
        "Social",
        "Productivity",
        "Utilities",
        "Media",
        "Finance",
        "Health",
        "Maps & Travel",
        "Reading & News",
        "Games",
        "Other",
    )

    fun categorize(packageName: String, rawLabel: String, appCategory: Int): String {
        val pkg = packageName.lowercase(Locale.US)
        val lbl = rawLabel.lowercase(Locale.US)

        if ("shealth" in pkg || "health" in pkg || "fitness" in pkg || "workout" in lbl || lbl == "health") {
            return "Health"
        }
        if ("upi" in pkg || "bhim" in pkg || "pay" in pkg || "bank" in pkg || "wallet" in pkg ||
            "gpay" in pkg || "phonepe" in pkg || "paytm" in pkg || "amazon" in pkg || "flipkart" in pkg
        ) {
            return "Finance"
        }
        if ("whatsapp" in pkg || "telegram" in pkg || "instagram" in pkg || "facebook" in pkg ||
            "messaging" in pkg || "mms" in pkg || "dialer" in pkg || "contacts" in pkg ||
            "discord" in pkg || "snapchat" in pkg || "signal" in pkg
        ) {
            return "Social"
        }
        if ("music" in pkg || "youtube" in pkg || "spotify" in pkg || "netflix" in pkg ||
            "gallery" in pkg || "camera" in pkg || "photos" in pkg || "video" in pkg
        ) {
            return "Media"
        }
        if ("chatgpt" in pkg || "openai" in pkg || "docs" in pkg || "sheets" in pkg ||
            "drive" in pkg || "mail" in pkg || "gmail" in pkg || "calendar" in pkg ||
            "notes" in pkg || "keep" in pkg || "slack" in pkg || "notion" in pkg || "meet" in pkg
        ) {
            return "Productivity"
        }
        if ("maps" in pkg || "uber" in pkg || "ola" in pkg || "irctc" in pkg || "rail" in pkg) {
            return "Maps & Travel"
        }
        if ("settings" in pkg || "clock" in pkg || "calc" in pkg || "browser" in pkg ||
            "chrome" in pkg || "files" in pkg || "myfiles" in pkg || "vending" in pkg ||
            "authenticator" in pkg || "recorder" in pkg
        ) {
            return "Utilities"
        }

        return when (appCategory) {
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
            ApplicationInfo.CATEGORY_AUDIO,
            ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_IMAGE -> "Media"
            ApplicationInfo.CATEGORY_MAPS -> "Maps & Travel"
            ApplicationInfo.CATEGORY_NEWS -> "Reading & News"
            ApplicationInfo.CATEGORY_GAME -> "Games"
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> "Utilities"
            else -> "Other"
        }
    }

    fun allFolderIds(prefs: Prefs): List<String> {
        val base = LinkedHashSet<String>()
        for (id in prefs.folderOrder) base.add(id)
        for (id in prefs.customFolders) base.add(id)
        for (id in DEFAULT_CATEGORIES) base.add(id)
        return base.toList()
    }

    fun build(context: Context, apps: List<AppEntry>, prefs: Prefs? = null): List<AppFolder> {
        val pm = context.packageManager
        val overrides = prefs?.appFolderOverrides ?: emptyMap()
        val renames = prefs?.customFolderNames ?: emptyMap()
        val hidden = prefs?.hiddenFolders ?: emptySet()
        val customList = prefs?.customFolders ?: emptyList()

        val allIds = LinkedHashSet<String>()
        if (prefs != null) {
            for (id in prefs.folderOrder) allIds.add(id)
        }
        for (id in customList) allIds.add(id)
        for (id in DEFAULT_CATEGORIES) allIds.add(id)

        val buckets = LinkedHashMap<String, ArrayList<AppEntry>>()
        for (id in allIds) buckets[id] = ArrayList()

        for (app in apps) {
            val forced = overrides[app.key]
            val targetId = if (!forced.isNullOrEmpty() && forced in buckets) {
                forced
            } else {
                val cat = try {
                    pm.getApplicationInfo(app.packageName, 0).category
                } catch (_: Exception) {
                    ApplicationInfo.CATEGORY_UNDEFINED
                }
                val defCat = categorize(app.packageName, app.rawLabel, cat)
                if (defCat in hidden) "Other" else defCat
            }
            buckets.getOrPut(targetId) { ArrayList() }.add(app)
        }

        // Merge single-item default uncustomized buckets into Other when unhidden & unassigned
        val smallDefaultKeys = DEFAULT_CATEGORIES.filter {
            it != "Other" && it !in customList && it !in hidden && (buckets[it]?.size == 1) &&
                buckets[it]!!.none { app -> overrides[app.key] == it }
        }
        if (smallDefaultKeys.size >= 2) {
            val other = buckets.getOrPut("Other") { ArrayList() }
            for (k in smallDefaultKeys) {
                other.addAll(buckets[k]!!)
                buckets[k]!!.clear()
            }
            other.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayLabel })
        }

        val out = ArrayList<AppFolder>()
        for (id in allIds) {
            if (id in hidden) continue
            val list = buckets[id] ?: continue
            if (list.isNotEmpty() || id in customList) {
                val display = renames[id]?.trim().takeUnless { it.isNullOrEmpty() } ?: id
                out.add(AppFolder(id = id, title = display, apps = list))
            }
        }
        return out
    }
}

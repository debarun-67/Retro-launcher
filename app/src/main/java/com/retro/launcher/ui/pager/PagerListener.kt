package com.retro.launcher.ui.pager

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.retro.launcher.core.BgExecutor
import com.retro.launcher.core.Prefs
import com.retro.launcher.data.BatteryTracker
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class PagerPage(
    val sender: String,
    val messageText: String?, // null when hidden by Pager setting or lock-screen sensitive rules
    val postTime: Long,
)

/**
 * Passive NotificationListenerService for the LCD Pager and custom status bar notification dots.
 * Returns immediately in callbacks unless actively observed while visible.
 */
class PagerListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        activeCallback?.let { cb -> BgExecutor.postMain(cb) }
        statusCallback?.let { cb -> BgExecutor.postMain(cb) }
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let { recordNotification(it) }
        BatteryTracker.sampleSticky(applicationContext)
        activeCallback?.let { cb -> BgExecutor.postMain(cb) }
        statusCallback?.let { cb -> BgExecutor.postMain(cb) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        BatteryTracker.sampleSticky(applicationContext)
        activeCallback?.let { cb -> BgExecutor.postMain(cb) }
        statusCallback?.let { cb -> BgExecutor.postMain(cb) }
    }

    companion object {
        @Volatile
        var instance: PagerListener? = null
            private set

        @Volatile
        var activeCallback: (() -> Unit)? = null

        @Volatile
        var statusCallback: (() -> Unit)? = null

        private val recentPostTimes = ConcurrentHashMap<String, Long>()

        private fun recordNotification(sbn: StatusBarNotification) {
            if (sbn.packageName == packageNamePlaceholder(sbn)) return
            val n = sbn.notification ?: return
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
            if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
            val postStamp = if (n.`when` > 0L) n.`when` else sbn.postTime
            val prev = recentPostTimes[sbn.key]
            if (prev != null && prev == postStamp) return
            recentPostTimes[sbn.key] = postStamp
            if (recentPostTimes.size > 256) recentPostTimes.clear()

            val ctx = instance?.applicationContext ?: return
            if (sbn.packageName == ctx.packageName) return
            val prefs = Prefs(ctx)
            val now = System.currentTimeMillis()
            val cal = Calendar.getInstance().apply { timeInMillis = now }
            val dayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)

            val hours = if (prefs.notifHourlyDate == dayStr && prefs.notifHourlyCsv.isNotEmpty()) {
                val parsed = prefs.notifHourlyCsv.split(',').map { it.toIntOrNull() ?: 0 }
                IntArray(24) { i -> parsed.getOrElse(i) { 0 } }
            } else {
                IntArray(24)
            }
            hours[hour] = hours[hour] + 1
            prefs.notifHourlyDate = dayStr
            prefs.notifHourlyCsv = hours.joinToString(",")

            val hist = prefs.notifDailyHistory.toMutableMap()
            hist[dayStr] = hours.sum().toString()
            if (hist.size > 35) {
                val keepKeys = hist.keys.sorted().takeLast(35).toHashSet()
                hist.keys.retainAll(keepKeys)
            }
            prefs.notifDailyHistory = hist

            val pkg = sbn.packageName
            if (!pkg.isNullOrBlank()) {
                val appMap = if (prefs.notifAppDate == dayStr) {
                    prefs.notifAppCounts.toMutableMap()
                } else {
                    mutableMapOf()
                }
                val prevCnt = appMap[pkg]?.toIntOrNull() ?: 0
                appMap[pkg] = (prevCnt + 1).toString()
                prefs.notifAppDate = dayStr
                prefs.notifAppCounts = appMap
            }
        }

        private fun packageNamePlaceholder(sbn: StatusBarNotification): String =
            if (sbn.packageName == "android" || sbn.packageName == "com.android.systemui") sbn.packageName else ""

        fun readTodayNotificationHours(prefs: Prefs, now: Long = System.currentTimeMillis()): IntArray {
            val dayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
            if (prefs.notifHourlyDate != dayStr || prefs.notifHourlyCsv.isEmpty()) return IntArray(24)
            val parsed = prefs.notifHourlyCsv.split(',').map { it.toIntOrNull() ?: 0 }
            return IntArray(24) { i -> parsed.getOrElse(i) { 0 } }
        }

        fun readTodayAppNotificationCounts(prefs: Prefs, now: Long = System.currentTimeMillis()): List<Pair<String, Int>> {
            val dayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
            if (prefs.notifAppDate != dayStr) return emptyList()
            return prefs.notifAppCounts.entries
                .mapNotNull { (pkg, raw) ->
                    val cnt = raw.toIntOrNull() ?: 0
                    if (cnt > 0) pkg to cnt else null
                }
                .sortedByDescending { it.second }
        }

        fun readNotificationCount(context: Context): Int {
            val svc = instance ?: return 0
            val active = try {
                svc.activeNotifications
            } catch (_: Exception) {
                return 0
            } ?: return 0
            val rankingMap = try {
                svc.currentRanking
            } catch (_: Exception) {
                null
            }
            val ranking = Ranking()
            val ownPkg = context.packageName
            var count = 0
            for (sbn in active) {
                if (sbn.packageName == ownPkg) continue
                val n = sbn.notification ?: continue
                if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
                val isOngoingSys = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0 &&
                    (sbn.packageName == "android" || sbn.packageName == "com.android.systemui")
                if (isOngoingSys) continue
                if (rankingMap != null && rankingMap.getRanking(sbn.key, ranking)) {
                    if (ranking.importance < NotificationManager.IMPORTANCE_LOW) continue
                }
                count++
            }
            return count
        }

        fun readAllowedPages(context: Context, prefs: Prefs): List<PagerPage> {
            val svc = instance ?: return emptyList()
            val active = try {
                svc.activeNotifications
            } catch (_: Exception) {
                return emptyList()
            } ?: return emptyList()
            val rankingMap = try {
                svc.currentRanking
            } catch (_: Exception) {
                null
            }

            val cr = context.contentResolver
            val lockShow = Settings.Secure.getInt(cr, "lock_screen_show_notifications", 1) != 0
            val lockAllowPrivate = Settings.Secure.getInt(cr, "lock_screen_allow_private_notifications", 1) != 0
            val ownPkg = context.packageName
            val ranking = Ranking()
            val pages = ArrayList<PagerPage>()

            for (sbn in active) {
                if (sbn.packageName == ownPkg) continue
                val n = sbn.notification ?: continue
                if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue

                if (rankingMap != null && rankingMap.getRanking(sbn.key, ranking)) {
                    if (!ranking.matchesInterruptionFilter()) continue
                }

                val extras = n.extras
                val title = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
                    ?: extras?.getCharSequence(Notification.EXTRA_TITLE)
                    ?: sbn.packageName
                val rawBody = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: extras?.getCharSequence(Notification.EXTRA_TEXT)

                val hideSensitiveBySystem = !lockShow ||
                    n.visibility == Notification.VISIBILITY_SECRET ||
                    (!lockAllowPrivate && n.visibility != Notification.VISIBILITY_PUBLIC)

                val showText = prefs.pagerShowMessageText && !hideSensitiveBySystem
                val body = if (showText) rawBody?.toString()?.trim()?.takeIf { it.isNotEmpty() } else null
                val sender = if (!lockShow) "Notification" else title.toString().trim().ifEmpty { sbn.packageName }

                pages.add(PagerPage(sender = sender, messageText = body, postTime = sbn.postTime))
            }

            pages.sortByDescending { it.postTime }
            return pages
        }
    }
}

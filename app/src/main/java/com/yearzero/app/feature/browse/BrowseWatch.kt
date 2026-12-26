package com.yearzero.app.feature.browse

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yearzero.app.AppContainer
import com.yearzero.app.R
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.safeNotify
import com.yearzero.app.core.service.Overlays
import com.yearzero.app.core.service.PaymentGuard
import com.yearzero.app.core.service.goHome
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.impulse.ImpulsePopupActivity
import com.yearzero.app.feature.impulse.UrgeOverlay
import com.yearzero.app.feature.impulse.data.ImpulseOutcome
import com.yearzero.app.feature.screenguard.ForegroundTracker
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.browseDataStore: DataStore<Preferences> by preferencesDataStore(name = "browse")

data class BrowseConfig(
    val shieldOn: Boolean = false,
    /** Nila asks after this many minutes in one browsing session; 0 = never. */
    val checkInMinutes: Int = 15,
    val extraSites: Set<String> = emptySet(),
    /** The private DNS the phone used before the shield, for example an ad blocker. */
    val upstreamHost: String? = null
)

class BrowseSettings(context: Context) {
    private val store = context.applicationContext.browseDataStore

    val config: Flow<BrowseConfig> = store.data.map { p ->
        BrowseConfig(p[SHIELD] ?: false, p[CHECK_IN] ?: 15, p[EXTRA].orEmpty(), p[UPSTREAM]?.takeIf { it.isNotBlank() })
    }.distinctUntilChanged()

    suspend fun current(): BrowseConfig = config.first()

    suspend fun setShield(on: Boolean) {
        store.edit { it[SHIELD] = on }
    }

    suspend fun setCheckIn(minutes: Int) {
        store.edit { it[CHECK_IN] = minutes.coerceIn(0, 120) }
    }

    suspend fun addSite(site: String) {
        store.edit { it[EXTRA] = it[EXTRA].orEmpty() + site }
    }

    suspend fun removeSite(site: String) {
        store.edit { it[EXTRA] = it[EXTRA].orEmpty() - site }
    }

    suspend fun setUpstream(host: String) {
        store.edit { it[UPSTREAM] = host }
    }

    private companion object {
        val SHIELD = booleanPreferencesKey("shield_on")
        val CHECK_IN = intPreferencesKey("check_in_minutes")
        val EXTRA = stringSetPreferencesKey("extra_sites")
        val UPSTREAM = stringPreferencesKey("upstream_host")
    }
}

/** The browsing apps Nila watches: every browser on the phone, and the feeds people get lost in. Never a payment app. */
object BrowseApps {
    private val FEEDS = setOf(
        "com.reddit.frontpage", "com.twitter.android", "com.google.android.youtube", "com.instagram.android", "com.facebook.katana",
        "com.snapchat.android", "com.tumblr", "com.quora.android", "com.pinterest", "com.discord", "org.telegram.messenger",
        "com.google.android.googlequicksearchbox", "com.heytap.browser"
    )

    fun watched(context: Context, guard: PaymentGuard): Set<String> {
        val pm = context.packageManager
        val anyPage = Intent(Intent.ACTION_VIEW, Uri.parse("http://yearzero.invalid")).addCategory(Intent.CATEGORY_BROWSABLE)
        val browsers = pm.queryIntentActivities(anyPage, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }
        val feeds = FEEDS.filter { pkg -> runCatching { pm.getApplicationInfo(pkg, 0).enabled }.getOrDefault(false) }
        return withoutPayments(browsers + feeds, guard.upiApps()) - context.packageName
    }

    fun withoutPayments(apps: Collection<String>, upiApps: Set<String>): Set<String> =
        apps.filterNot { PaymentGuard.isPaymentApp(it, upiApps) }.toSet()

    /** The provider of a fixed Private DNS, which would answer browsers before the shield could. Null when there is none. */
    fun fixedPrivateDns(context: Context): String? {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        if (android.os.Build.VERSION.SDK_INT < 28) return null
        return connectivity.activeNetwork?.let(connectivity::getLinkProperties)?.privateDnsServerName
    }
}

/** Follows one browsing session across several apps. Pure, so it is unit-tested. */
class BrowseSession {
    private var startedAt = 0L
    private var lastSeenAt = Long.MIN_VALUE / 2
    /** When the current stretch began: the session's start, or the last check-in. */
    private var stretchAt = 0L
    /** Set by a button on the check-in; until then the limit decides. */
    private var askAt: Long? = null

    /** Minutes in this session so far. */
    fun minutes(now: Long): Int = ((now - startedAt) / Times.MINUTE).toInt()

    /** Call every few seconds. True when it is time to check in. */
    fun update(browsing: Boolean, now: Long, limitMillis: Long): Boolean {
        if (!browsing) return false
        // Glancing at another app does not end a session; a real break does.
        if (now - lastSeenAt > BREAK_MILLIS) {
            startedAt = now
            stretchAt = now
            askAt = null
        }
        lastSeenAt = now
        // Worked out every time, so a new setting or bedtime counts at once.
        return now >= (askAt ?: (stretchAt + limitMillis))
    }

    fun asked(now: Long) {
        stretchAt = now
        askAt = null
    }

    fun quietUntil(at: Long) {
        askAt = at
    }

    private companion object {
        const val BREAK_MILLIS = 2 * Times.MINUTE
    }
}

/** Nila's check-in when a browsing session runs long, or runs past bedtime. */
class BrowseWatch(private val context: Context, private val container: AppContainer) {
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    /** Runs until cancelled; call it off the main thread. */
    suspend fun run(screenOn: Flow<Boolean>) {
        val session = BrowseSession()
        combine(screenOn, container.browseSettings.config.map { it.checkInMinutes }) { on, minutes -> if (on) minutes else 0 }
            .distinctUntilChanged().collectLatest { minutes -> if (minutes > 0) watch(session, minutes) }
    }

    private suspend fun watch(session: BrowseSession, minutes: Int) {
        val apps = BrowseApps.watched(context, container.paymentGuard)
        val tracker = ForegroundTracker()
        var from = System.currentTimeMillis() - 3 * Times.HOUR
        while (true) {
            val now = System.currentTimeMillis()
            tracker.update(container.screenUsage.events(from, now))
            from = now - OVERLAP_MILLIS
            val app = tracker.current?.takeIf { it in apps && !keyguard.isKeyguardLocked && !Overlays.isShowing }
            val bedtime = container.routine.current().bedtime
            val limit = if (bedtime.contains(Times.minuteOfDay(now))) minOf(minutes, LATE_MINUTES) else minutes
            if (session.update(app != null, now, limit * Times.MINUTE) && app != null) {
                // Asked again after the same stretch unless a button on the check-in says otherwise.
                session.asked(now)
                checkIn(session, container.screenGuard.labelOf(app), session.minutes(now))
            }
            delay(POLL_MILLIS)
        }
    }

    private suspend fun checkIn(session: BrowseSession, label: String, minutes: Int) {
        val due = container.learning.dao.due(container.learning.today()).firstOrNull()?.title
        val shown = Overlays.show(context) { dismiss ->
            CheckInContent(
                appLabel = label, minutes = minutes, topicDue = due,
                onLeave = { context.goHome(); dismiss() },
                onUrge = { ImpulsePopupActivity.open(context); dismiss() },
                onMore = { quiet -> session.quietUntil(System.currentTimeMillis() + quiet * Times.MINUTE); dismiss() }
            )
        }
        if (!shown) notify(context, "$minutes minutes in $label", due?.let { "Nila: \"$it\" is waiting in Voyage." } ?: "Nila: is this still what you came for?")
    }

    private companion object {
        const val POLL_MILLIS = 4_000L
        const val OVERLAP_MILLIS = 10_000L
        const val LATE_MINUTES = 5
    }
}

/** What happens when the shield refuses an adult site: it is counted, never named, and Nila steps in. */
class BrowseTriggers(private val context: Context, private val container: AppContainer) {
    private val lastAt = AtomicLong(0)

    /** One page asks for many names, so only the first in a while counts. */
    fun onAdultSite() {
        val now = System.currentTimeMillis()
        val last = lastAt.get()
        if (now - last < QUIET_MILLIS || !lastAt.compareAndSet(last, now)) return
        container.appScope.launch {
            val event = container.impulse.log(ImpulseOutcome.BLOCKED, now)
            if (!UrgeOverlay.show(context, event)) notify(context, "Hold the helm", "Tap for a two-minute reset with Nila.")
        }
    }

    private companion object {
        const val QUIET_MILLIS = 90_000L
    }
}

private fun notify(context: Context, title: String, text: String) {
    val open = android.app.PendingIntent.getActivity(
        context, NotificationIds.BROWSE, ImpulsePopupActivity.intent(context),
        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
    )
    NotificationManagerCompat.from(context).safeNotify(
        NotificationIds.BROWSE,
        NotificationCompat.Builder(context, Channels.LIMITS)
            .setSmallIcon(R.drawable.ic_stat_yearzero).setContentTitle(title).setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(open).setAutoCancel(true).build()
    )
}

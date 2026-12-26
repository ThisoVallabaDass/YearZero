package com.yearzero.app.core.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.screenguard.ScreenUsageReader
import com.yearzero.app.feature.screenguard.UsageEventLite
import com.yearzero.app.feature.screenguard.UsageMath

/**
 * Keeps YearZero out of the way of payments. Google Pay refuses to pay in two cases:
 * - A sideloaded app has an accessibility service switched on. The refusal sticks until the phone
 *   restarts, so pausing the service is no cure: YearZero must not have one at all (enforced by
 *   GooglePaySafetyTest).
 * - Another app is drawing over the screen. [Overlays] asks here before it covers anything, and
 *   steps aside if a payment app opens underneath.
 */
class PaymentGuard(private val context: Context, private val usage: ScreenUsageReader) {

    /**
     * True if YearZero may cover the screen: the app in front is known and is not a payment app.
     * Without Usage access the app in front is unknown, so the answer is no.
     */
    fun isClear(now: Long = System.currentTimeMillis()): Boolean =
        isPaying(usage.events(now - LOOKBACK_MILLIS, now), now, upiApps()) == false

    /** True if a payment app or a UPI PIN screen has come to the front since [from]. */
    fun paymentOpenedSince(from: Long, now: Long): Boolean =
        isPaying(usage.events(from, now), now, upiApps()) == true

    /** Apps that accept UPI payment links, so one installed next month is protected without an update. */
    fun upiApps(): Set<String> = context.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")), PackageManager.MATCH_ALL)
        .mapTo(HashSet()) { it.activityInfo.packageName } - MOSTLY_NOT_PAYMENTS

    companion object {
        /** NPCI's PIN screen. It runs inside whichever app started the payment, shopping and chat apps included. */
        const val UPI_PIN_SCREENS = "org.npci.upi."

        private const val LOOKBACK_MILLIS = 3 * Times.HOUR
        private const val AFTER_PIN_MILLIS = 2 * Times.MINUTE

        /** Google Pay does not register for UPI links, so the well-known apps are listed as well. */
        private val KNOWN = setOf(
            "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
            "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus", "com.sbi.upi", "com.snapwork.hdfc", "com.axis.mobile",
            "com.dreamplug.androidapp", "com.mobikwik_new", "com.freecharge.android"
        )

        /** Take UPI payments but are mostly used for other things; only their PIN screen counts. */
        private val MOSTLY_NOT_PAYMENTS = setOf(
            "in.amazon.mShop.android.shopping", "com.flipkart.android", "com.whatsapp", "com.whatsapp.w4b"
        )

        /** Unlock prompts, permission dialogs and sign-in sheets shown on behalf of the app behind them. */
        private val PROMPT_HOSTS = setOf(
            "android", "com.android.settings", "com.android.systemui", "com.google.android.gms",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller"
        )

        fun isPaymentApp(packageName: String, upiApps: Set<String>): Boolean =
            packageName in KNOWN || packageName in upiApps || packageName.contains("bank", ignoreCase = true)

        /** Whether the last screen in [events] belongs to a payment. Null if they don't show one. */
        fun isPaying(events: List<UsageEventLite>, now: Long, upiApps: Set<String>): Boolean? {
            val opened = events.filter { it.type == UsageMath.ACTIVITY_RESUMED }
            if (opened.any { it.isUpiPin && now - it.timeMillis < AFTER_PIN_MILLIS }) return true
            val front = opened.lastOrNull { it.packageName !in PROMPT_HOSTS } ?: return null
            return isPaymentApp(front.packageName, upiApps)
        }
    }
}

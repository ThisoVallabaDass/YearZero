package com.yearzero.app.feature.finance

import android.content.Context
import android.content.SharedPreferences
import com.yearzero.app.feature.finance.capture.BankSmsIdentity
import com.yearzero.app.feature.finance.capture.CaptureAttempt
import com.yearzero.app.feature.finance.capture.CaptureOutcome
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.AccountType
import com.yearzero.app.feature.finance.domain.SmallTicketRule

/**
 * Every Vault setting in one place. SharedPreferences rather than DataStore because the
 * notification listener must decide synchronously, before it looks at any content.
 * Capture is off until it is knowingly switched on.
 */
class FinancePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("finance", Context.MODE_PRIVATE)

    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(listener)
    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    // Capture
    var enabled: Boolean
        get() = prefs.getBoolean(ENABLED, false)
        set(value) = prefs.edit().putBoolean(ENABLED, value).apply()

    var automaticSms: Boolean
        get() = prefs.getBoolean(AUTOMATIC_SMS, false)
        set(value) = prefs.edit().putBoolean(AUTOMATIC_SMS, value).apply()

    /** Recognised merchants (petrol pump, Swiggy, ...) go straight to the ledger. */
    var autoSave: Boolean
        get() = prefs.getBoolean("auto_save", true)
        set(value) = prefs.edit().putBoolean("auto_save", value).apply()

    /** The account detected payments are booked to; empty = the first bank account. */
    var defaultAccountId: String
        get() = prefs.getString("default_account", "").orEmpty()
        set(value) = prefs.edit().putString("default_account", value).apply()

    fun payingAccount(accounts: List<AccountEntity>): AccountEntity? =
        accounts.firstOrNull { it.id == defaultAccountId } ?: accounts.firstOrNull { it.type == AccountType.BANK }

    fun isSelected(packageName: String): Boolean = prefs.getBoolean(APP + packageName, false)

    fun selectedPackages(): Set<String> =
        prefs.all.filter { it.key.startsWith(APP) && it.value == true }.mapTo(mutableSetOf()) { it.key.removePrefix(APP) }

    fun setSelected(packageName: String, selected: Boolean) = prefs.edit().putBoolean(APP + packageName, selected).apply()

    /** Which app, when and what came of it. Message text is never written here. */
    fun recordAttempt(packageName: String, outcome: CaptureOutcome, timestamp: Long = System.currentTimeMillis()) {
        if (!isSelected(packageName) && !(automaticSms && packageName == BankSmsIdentity.SOURCE)) return
        prefs.edit().putString("outcome_$packageName", outcome.name).putLong(TIMESTAMP + packageName, timestamp).apply()
    }

    fun attempt(packageName: String): CaptureAttempt? {
        val outcome = prefs.getString("outcome_$packageName", null)
            ?.let { name -> CaptureOutcome.entries.firstOrNull { it.name == name } } ?: return null
        return CaptureAttempt(packageName, outcome, prefs.getLong(TIMESTAMP + packageName, 0L))
    }

    /** Asks the listener to look at the notifications that are already showing. */
    fun requestScan() = prefs.edit().putLong(SCAN, System.nanoTime()).apply()

    // Learned merchants: the category you picked last time for the same payee.
    fun learnedCategory(payee: String?): String? = payeeKey(payee)?.let { prefs.getString(LEARNED + it, null) }

    fun learn(payee: String?, categoryId: String) {
        val key = payeeKey(payee) ?: return
        if (categoryId.isNotBlank()) prefs.edit().putString(LEARNED + key, categoryId).apply()
    }

    // Quick add. Amounts are integer paise.
    var thresholdPaise: Long
        get() = prefs.getLong("quick_threshold", 2_000L)
        set(value) = prefs.edit().putLong("quick_threshold", value.coerceAtLeast(0L)).apply()

    var defaultCategoryId: String
        get() = prefs.getString("quick_category", "").orEmpty()
        set(value) = prefs.edit().putString("quick_category", value).apply()

    var recentAccountId: String
        get() = prefs.getString("quick_account", "").orEmpty()
        set(value) = prefs.edit().putString("quick_account", value).apply()

    fun rules(): List<SmallTicketRule> = prefs.getString("quick_rules", "").orEmpty().split(';').mapNotNull { entry ->
        val parts = entry.split('|')
        val limit = parts[0].toLongOrNull()
        if (parts.size != 2 || limit == null || limit <= 0L || parts[1].isBlank()) null else SmallTicketRule(limit, parts[1])
    }.sortedBy { it.maxPaise }

    fun putRule(maxPaise: Long, categoryId: String) {
        require(maxPaise > 0L && categoryId.isNotBlank())
        writeRules(rules().filterNot { it.maxPaise == maxPaise } + SmallTicketRule(maxPaise, categoryId))
    }

    fun removeRule(maxPaise: Long) = writeRules(rules().filterNot { it.maxPaise == maxPaise })

    private fun writeRules(rules: List<SmallTicketRule>) =
        prefs.edit().putString("quick_rules", rules.joinToString(";") { "${it.maxPaise}|${it.categoryId}" }).apply()

    /** The category a small expense gets without asking, or null when it should be chosen. */
    fun categoryFor(amountPaise: Long, validIds: Set<String>): String? {
        if (amountPaise > thresholdPaise) return null
        return rules().firstOrNull { amountPaise <= it.maxPaise && it.categoryId in validIds }?.categoryId
            ?: defaultCategoryId.takeIf { it in validIds }
    }

    /** The last day bills were checked, so the reminder comes at most once a day. */
    var lastBillCheck: String
        get() = prefs.getString("bill_check", "").orEmpty()
        set(value) = prefs.edit().putString("bill_check", value).apply()

    companion object {
        private const val ENABLED = "enabled"
        private const val AUTOMATIC_SMS = "automatic_sms"
        private const val APP = "app_"
        private const val LEARNED = "learned_"
        private const val TIMESTAMP = "timestamp_"
        private const val SCAN = "scan_request"

        /** True when a changed key affects what capture does (null = everything was cleared). */
        fun isCaptureSwitch(key: String?): Boolean =
            key == null || key == ENABLED || key == AUTOMATIC_SMS || key.startsWith(APP)

        fun startsScan(key: String?): Boolean = key == SCAN || key == ENABLED || key?.startsWith(APP) == true

        private val noise = setOf("upi", "pvt", "ltd", "private", "limited", "paid", "to", "the", "and", "pay", "payment")

        /** First two meaningful words, lower-cased: "HPCL PETROL PUMP 4412" -> "hpcl petrol". */
        fun payeeKey(payee: String?): String? {
            if (payee.isNullOrBlank()) return null
            val words = payee.lowercase().replace(Regex("[^a-z ]"), " ").split(' ')
                .filter { it.length >= 3 && it !in noise }.take(2)
            return words.takeIf { it.isNotEmpty() }?.joinToString(" ")
        }
    }
}

package com.yearzero.app.feature.finance.capture

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.yearzero.app.feature.finance.FinancePreferences
import com.yearzero.app.feature.finance.FinanceRepository
import com.yearzero.app.feature.finance.InsertResult
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.CategoryRules
import com.yearzero.app.feature.finance.domain.MealSuggestions
import java.math.BigDecimal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

data class CaptureSource(val label: String, val packageName: String)

enum class CaptureOutcome { CAPTURED, ALREADY_IN_REVIEW, ONGOING, NO_READABLE_TEXT, NOT_RECOGNIZED, SAVE_FAILED }

data class CaptureAttempt(val sourcePackage: String, val outcome: CaptureOutcome, val timestamp: Long)

/** Apps whose payment notifications can be read, each only after it is switched on. */
object CaptureSources {
    val PAYMENTS = listOf(
        CaptureSource("Google Pay", "com.google.android.apps.nbu.paisa.user"),
        CaptureSource("PhonePe", "com.phonepe.app"),
        CaptureSource("Paytm", "net.one97.paytm"),
        CaptureSource("Google Messages · bank alerts", BankSmsIdentity.SOURCE)
    )
    private val MAIL = listOf(
        CaptureSource("Gmail · bank email alerts", "com.google.android.gm"),
        CaptureSource("Outlook · bank email alerts", "com.microsoft.office.outlook"),
        CaptureSource("Samsung Email · bank email alerts", "com.samsung.android.email.provider"),
        CaptureSource("Proton Mail · bank email alerts", "ch.protonmail.android")
    )

    fun isMail(packageName: String): Boolean = PAYMENTS.none { it.packageName == packageName }

    /** The known apps that are installed, plus any other mail app on the phone. */
    fun installed(context: Context): List<CaptureSource> {
        val packages = context.packageManager
        val known = PAYMENTS + MAIL
        val otherMail = packages.queryIntentActivities(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:vault@example.invalid")), 0)
            .mapNotNull { info ->
                val name = info.activityInfo?.packageName ?: return@mapNotNull null
                if (name == context.packageName || known.any { it.packageName == name }) null
                else CaptureSource("${info.loadLabel(packages)} · bank email alerts", name)
            }.distinctBy { it.packageName }
        return known.filter { packages.getLaunchIntentForPackage(it.packageName) != null } + otherMail
    }

    fun label(packageName: String): String =
        if (packageName == BankSmsIdentity.SOURCE) "Bank message"
        else (PAYMENTS + MAIL).firstOrNull { it.packageName == packageName }?.label ?: "Payment app"
}

/** Result of an automatic save: what was recorded and where. */
data class AutoSaved(val categoryId: String, val categoryLabel: String)

/** One path for every detected payment: store it, then book it or ask about it. */
class CaptureProcessor(
    private val context: Context,
    private val ledger: FinanceRepository,
    private val capture: CaptureRepository,
    private val prefs: FinancePreferences
) {
    /** Returns null when the message is not a bank debit or credit alert. */
    suspend fun bankMessage(sender: String, text: String, time: Long): CaptureOutcome? {
        val debit = BankNotificationParser.parse(sender, text)
        val amount = (debit ?: BankNotificationParser.parseCredit(sender, text))?.amountPaise ?: return null
        val item = capture.enqueueBankSms(
            sender, text, time, amount,
            type = if (debit == null) TransactionType.INCOME else TransactionType.EXPENSE,
            bankBalancePaise = BankNotificationParser.parseAvailableBalance(text),
            purposeHint = if (debit != null) BankNotificationParser.debitPurpose(text) else null,
            payee = if (debit != null) BankNotificationParser.merchantText(text) else null
        ) ?: return CaptureOutcome.ALREADY_IN_REVIEW
        announce(item)
        return CaptureOutcome.CAPTURED
    }

    suspend fun payment(item: PendingUpiEntity): CaptureOutcome {
        if (!capture.enqueueUpi(item)) return CaptureOutcome.ALREADY_IN_REVIEW
        announce(item)
        return CaptureOutcome.CAPTURED
    }

    /** The payment is already safe in the inbox, so nothing here may fail the capture. */
    private suspend fun announce(item: PendingUpiEntity) {
        try {
            // Accounts and categories may not exist yet if a payment arrives before the Vault was opened.
            ledger.initialize()
            val saved = autoSave(item)
            if (saved != null) return PaymentNotifier.saved(context, item, saved)
            val meal = if (item.type == TransactionType.INCOME) null
            else MealSuggestions.suggest(item.amountPaise, item.occurredAtEpochMillis, ledger.transactions.first(), payee = item.payee)
            PaymentNotifier.review(context, item, meal?.label)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            PaymentNotifier.review(context, item, null)
        }
    }

    /** Learned choices beat built-in keywords. Investments and debts keep their own review flow. */
    fun suggest(item: PendingUpiEntity): String? {
        if (item.type != TransactionType.EXPENSE || item.purposeHint != null) return null
        return prefs.learnedCategory(item.payee) ?: CategoryRules.suggest(item.payee)
    }

    /**
     * Saves the expense straight to the ledger when the merchant is recognised. Anything uncertain
     * (no match, possible duplicate, no account) returns null and stays in the review inbox.
     */
    private suspend fun autoSave(item: PendingUpiEntity): AutoSaved? {
        if (!prefs.autoSave) return null
        val categoryId = suggest(item) ?: return null
        val paise = item.amountPaise ?: return null
        val account = prefs.payingAccount(ledger.accounts.first()) ?: return null
        val category = ledger.categories.first().firstOrNull { it.id == categoryId } ?: return null
        val result = capture.confirmPendingUpi(
            item.id, BigDecimal.valueOf(paise, 2).toPlainString(), account.id, categoryId,
            item.payee?.let { "Paid to $it" }.orEmpty().take(300)
        )
        return if (result == InsertResult.Inserted) AutoSaved(category.id, "${category.emoji} ${category.name}") else null
    }
}

package com.yearzero.app.feature.finance.capture

import android.content.Context
import android.database.Cursor
import android.provider.Telephony
import com.yearzero.app.feature.finance.data.TransactionType
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Only counts survive the scan. SMS bodies, senders and account identifiers are never stored.
data class SmsImportResult(val scanned: Int, val added: Int, val alreadySeen: Int, val credits: Int, val skipped: Int)

object RecentSmsImporter {
    private val credit = Regex("""\b(?:credited|received)\b""", RegexOption.IGNORE_CASE)

    suspend fun importLatest(context: Context, repository: CaptureRepository): SmsImportResult = withContext(Dispatchers.IO) {
        val columns = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        val cursor = context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, columns,
            null, null, "date DESC, _id DESC") ?: error("SMS inbox unavailable")
        cursor.use { importCursor(it, repository) }
    }

    internal suspend fun importCursor(cursor: Cursor, repository: CaptureRepository): SmsImportResult {
        val addressIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
        val bodyIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
        val dateIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
        var scanned = 0
        var added = 0
        var alreadySeen = 0
        var credits = 0
        var skipped = 0
        while (scanned < 10 && cursor.moveToNext()) {
            coroutineContext.ensureActive()
            scanned++
            val sender = cursor.getString(addressIndex).orEmpty()
            val body = cursor.getString(bodyIndex).orEmpty()
            val date = cursor.getLong(dateIndex)
            val debit = BankNotificationParser.parse(sender, body)
            if (debit != null) {
                if (repository.enqueueBankSms(sender, body, date, debit.amountPaise!!,
                        bankBalancePaise = BankNotificationParser.parseAvailableBalance(body),
                        purposeHint = BankNotificationParser.debitPurpose(body),
                        payee = BankNotificationParser.merchantText(body)) != null) added++
                else alreadySeen++
            } else if (BankNotificationParser.parseCredit(sender, body)?.amountPaise?.let { amount ->
                    if (repository.enqueueBankSms(sender, body, date, amount, TransactionType.INCOME,
                            BankNotificationParser.parseAvailableBalance(body)) != null) added++
                    else alreadySeen++
                    true
                } == true) credits++
            else if (BankNotificationParser.isBankSender(sender) && credit.containsMatchIn(body)) credits++
            else skipped++
        }
        return SmsImportResult(scanned, added, alreadySeen, credits, skipped)
    }
}

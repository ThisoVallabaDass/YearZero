package com.yearzero.app.feature.finance.capture

import java.math.BigDecimal

/** Bank senders are a heuristic, never proof of payment. Every result requires review. */
object BankNotificationParser {
    private val axisIdentity = Regex("""\baxis\s*bank\b|@(?:[a-z0-9.-]+\.)?axisbank\.com\b""", RegexOption.IGNORE_CASE)
    private val bankSender = Regex("""^[A-Z]{2}-[A-Z0-9]{6}(?:-[A-Z])?$""", RegexOption.IGNORE_CASE)
    private val debit = Regex("""\bdebited\b""", RegexOption.IGNORE_CASE)
    private val credit = Regex("""\bcredited\b""", RegexOption.IGNORE_CASE)
    private val unsafeCredit = Regex("""\b(?:otp|pin|passcode|refund|reversal|cashback|failed|pending|request)\b""", RegexOption.IGNORE_CASE)
    private val currency = "(?:₹|INR|Rs\\.?)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9,]|\\.[0-9])"
    private val validMoney = Regex("""(?:\d+|\d{1,3}(?:,\d{3})+|\d{1,2}(?:,\d{2})*,\d{3})(?:\.\d{1,2})?""")
    private val creditThenAmount = Regex("""\bcredited\b(?:(?!\b(?:bal|balance)\b).){0,55}?$currency""", RegexOption.IGNORE_CASE)
    private val amountThenCredit = Regex("""$currency.{0,35}?\bcredited\b""", RegexOption.IGNORE_CASE)
    private val availableBalance = Regex("""\b(?:avl|available)\s+bal(?:ance)?\b\s*(?:is|of|:|=)?\s*$currency""",
        RegexOption.IGNORE_CASE)
    private val outgoingFromAccount = Regex(
        """\b(?:sent|paid|spent|withdrawn|transferred)\b.{0,100}\bfrom\s+(?:your\s+)?(?:a/c|ac|acct|account)\b""",
        RegexOption.IGNORE_CASE
    )
    private val cardSpend = Regex(
        """\bspent\b.{0,60}\b(?:on|using|with)\b.{0,40}\bcard\b""",
        RegexOption.IGNORE_CASE
    )
    private val successfulDebitCardTxn = Regex(
        """\b(?:txn|transaction|payment)\b.{0,100}\b(?:successful|completed)\b""",
        RegexOption.IGNORE_CASE
    )
    private val debitCard = Regex(
        """\bdebit\s+card\b""",
        RegexOption.IGNORE_CASE
    )
    fun isBankSender(sender: String): Boolean = bankSender.matches(
        sender.replace(Regex("""\p{Cf}"""), "").trim()
    )
    fun parse(sender: String, text: String): ParsedUpiDebit? {
        if (!isBankSender(sender)) return null
        val normalized = text.replace(Regex("""\p{Cf}"""), "").replace(Regex("""\s+"""), " ")
        val isDebit = debit.containsMatchIn(normalized)
        val isOutgoingFromAccount = outgoingFromAccount.containsMatchIn(normalized)
        val isCardSpend = cardSpend.containsMatchIn(normalized)
        val isDebitCardTxn = debitCard.containsMatchIn(normalized) && successfulDebitCardTxn.containsMatchIn(normalized)
        if (!isDebit && !isOutgoingFromAccount && !isCardSpend && !isDebitCardTxn) return null
        val parsed = UpiNotificationParser.parse("", normalized) ?: return null
        if (parsed.amountPaise == null) return null
        // Bank messages often contain account identifiers where a payee would appear.
        return parsed.copy(payee = null)
    }

    /** Email notifications are untrusted hints and always enter the review inbox. */
    fun parseAxisEmail(title: String, body: String): ParsedUpiDebit? {
        val text = "$title $body"
        if (!axisIdentity.containsMatchIn(text) || !debit.containsMatchIn(text)) return null
        return UpiNotificationParser.parse(title, body)?.takeIf { it.amountPaise != null }
            ?.copy(payee = null)
    }

    fun parseCredit(sender: String, text: String): ParsedUpiDebit? {
        if (!isBankSender(sender)) return null
        val normalized = text.replace(Regex("""\p{Cf}"""), "").replace(Regex("""\s+"""), " ")
        if (!credit.containsMatchIn(normalized) || debit.containsMatchIn(normalized) ||
            unsafeCredit.containsMatchIn(normalized)) return null
        val raw = creditThenAmount.find(normalized)?.groupValues?.get(1)
            ?: amountThenCredit.find(normalized)?.takeIf { match ->
                !Regex("""\b(?:avl|available)\s+bal(?:ance)?\b""", RegexOption.IGNORE_CASE)
                    .containsMatchIn(normalized.take(match.range.first).takeLast(25))
            }?.groupValues?.get(1) ?: return null
        if (!validMoney.matches(raw)) return null
        val amount = runCatching { BigDecimal(raw.replace(",", "")).movePointRight(2).longValueExact() }
            .getOrNull()?.takeIf { it > 0 } ?: return null
        return ParsedUpiDebit(amount, null)
    }

    fun parseAvailableBalance(text: String): Long? {
        val raw = availableBalance.find(text.replace(Regex("""\s+"""), " "))?.groupValues?.get(1)
            ?: return null
        if (!validMoney.matches(raw)) return null
        return runCatching { BigDecimal(raw.replace(",", "")).movePointRight(2).longValueExact() }
            .getOrNull()?.takeIf { it >= 0L }
    }

    private val merchantAfter = Regex(
        """\b(?:to|at|towards|info[:\-]?)\s+([A-Za-z0-9][A-Za-z0-9 &.'@_-]{2,40}?)(?=\s+(?:on|via|ref|upi|avl|bal|using|from|txn)\b|[.,;]|$)""",
        RegexOption.IGNORE_CASE)
    private val upiPath = Regex("""\bUPI/(?:P2[AMP]/)?\d{6,}/([^/\n]{3,40})""", RegexOption.IGNORE_CASE)
    private val notMerchant = Regex("""^(?:a/?c|acct?|account|your|xx|\*|card|bank|you)\b""", RegexOption.IGNORE_CASE)

    /**
     * Best-effort merchant/recipient from a bank message ("... to HPCL PETROL PUMP on ..."),
     * falling back to a recognised keyword such as "petrol". Used only for categorization.
     */
    fun merchantText(text: String): String? {
        val normalized = text.replace(Regex("""\p{Cf}"""), "").replace(Regex("""\s+"""), " ")
        upiPath.find(normalized)?.groupValues?.get(1)
            ?.replace(Regex("""\s+(?:info|ref|remarks?|upi|on)\b.*$""", RegexOption.IGNORE_CASE), "")
            ?.trim(' ', '.')?.takeIf { it.isNotBlank() }?.let { return it }
        merchantAfter.findAll(normalized).map { it.groupValues[1].trim(' ', '.', '-') }
            .firstOrNull { it.length >= 3 && !notMerchant.containsMatchIn(it) }
            ?.let { return it }
        return com.yearzero.app.feature.finance.domain.CategoryRules.matchedText(normalized)
    }

    fun debitPurpose(text: String): String? = when {
        Regex("""\b(?:sip|mutual fund|mutual funds|investment installment)\b""",
            RegexOption.IGNORE_CASE).containsMatchIn(text) -> "INVESTMENT"
        Regex("""\b(?:emi|loan installment|credit card bill|card bill payment)\b""",
            RegexOption.IGNORE_CASE).containsMatchIn(text) -> "DEBT"
        else -> null
    }
}

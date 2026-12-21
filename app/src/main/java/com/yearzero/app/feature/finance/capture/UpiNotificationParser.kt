package com.yearzero.app.feature.finance.capture

import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.util.Locale

data class ParsedUpiDebit(val amountPaise: Long?, val payee: String?)

/**
 * Conservative parser: recognizes plausible OUTGOING payments only.
 * Not an authorization source, and not a guarantee of completed settlement.
 * The user must confirm amount, category, and account before recording an expense.
 */
object UpiNotificationParser {
    private val outgoing = Regex(
        """\b(?:paid|sent|debited|spent|withdrawn)\b|\btransferred\b(?=.{0,100}\bfrom\s+(?:your\s+)?(?:a/c|ac|acct|account)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val successfulPayment = Regex(
        """\b(?:payment|transaction|txn)\b.{0,100}\b(?:successful|completed|complete)\b|\b(?:successful|completed)\b.{0,40}\b(?:payment|txn)\b""",
        RegexOption.IGNORE_CASE
    )
    private val exclude = Regex(
        """\b(?:failed|failure|declined|cancelled|canceled|unsuccessful|pending|processing|request(?:ed)?|received|credited|refund(?:ed)?|revers(?:ed|al)|cashback|otp|passcode|pin)\b""",
        RegexOption.IGNORE_CASE
    )
    private val notCompleted = Regex(
        """\b(?:(?:will|may|would|should|can)\s+(?:(?:be|get)\s+)?|(?:has|have)\s+not\s+(?:yet\s+)?(?:been\s+)?|not\s+(?:yet\s+)?(?:(?:be|been)\s+)?|to\s+be\s+)(?:paid|sent|debited|spent|withdrawn|transferred|successful|completed|complete)\b""",
        RegexOption.IGNORE_CASE
    )
    private val conditional = Regex("""\b(?:if|unless)\b""", RegexOption.IGNORE_CASE)
    // A debit may end with a bank's generic security advice. Only ignore a complete
    // advice sentence with no digits; actual OTP/PIN messages still fail closed.
    private val securityAdvice = Regex(
        """(?:^|(?<=[.!?]))\s*(?:never|do\s+not|don't)\s+(?:share|disclose)\b[^.!?]*(?:[.!?]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val currencyAmount = Regex(
        """(?:₹|\bINR\b|\bRs\.?(?=\s|\d))\s*([0-9][0-9,.]*)""",
        RegexOption.IGNORE_CASE
    )
    private val validAmount = Regex("""(?:\d+|\d{1,3}(?:,\d{3})+|\d{1,2}(?:,\d{2})*,\d{3})(?:\.\d{1,2})?""")
    private val balancePrefix = Regex(
        """\b(?:balance|bal\.?|limit)\s*(?:(?:is|of)\s*)?[:=.-]?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val payeePattern = Regex(
        """\b(?:to|at)\s+([A-Za-z][A-Za-z0-9 .&@'_-]{1,58})""",
        RegexOption.IGNORE_CASE
    )
    private val endPayee = Regex("""\b(?:on|using|via|with|from|ref|upi|transaction|successfully|has|was|is|bank|account)\b.*$""", RegexOption.IGNORE_CASE)

    fun parse(title: String, body: String): ParsedUpiDebit? {
        val fullText = "$title $body".replace(Regex("""\p{Cf}"""), "")
            .replace(Regex("""\s+"""), " ").trim()
        val withoutAdvice = securityAdvice.replace(fullText) { advice ->
            if (advice.value.any(Char::isDigit)) advice.value else " "
        }
        if (exclude.containsMatchIn(withoutAdvice) || notCompleted.containsMatchIn(withoutAdvice)) return null
        // Do not cut through a numeric token: a truncated long notification must
        // never turn Rs.123456 into Rs.12.
        val text = fullText
        val actions = outgoing.findAll(text).toList()
        val success = successfulPayment.containsMatchIn(text) && currencyAmount.containsMatchIn(text)
        if (actions.isEmpty() && !success) return null
        // A success expression can span a title and conditional body; inspect its
        // full lead-in rather than stopping at the first word "Payment".
        val eventStart = actions.firstOrNull()?.range?.first
            ?: successfulPayment.find(text)?.range?.let { it.last + 1 } ?: 0
        // "If Rs.50 was debited..." is advice, not evidence of a completed debit.
        // A later "If not you, contact..." footer does not alter a preceding debit.
        if (conditional.containsMatchIn(text.take(eventStart).takeLast(100))) return null

        val matches = currencyAmount.findAll(text).filterNot { match ->
            balancePrefix.containsMatchIn(text.substring(0, match.range.first).takeLast(40))
        }.toList()
        // Consume the complete numeric token before validation, so Rs.1.999 cannot
        // silently become Rs.1.99 and malformed comma grouping cannot change value.
        val amounts = matches.map { match ->
            val raw = match.groupValues[1].trimEnd(',', '.')
            if (text.getOrNull(match.range.last + 1)?.isLetterOrDigit() == true || !validAmount.matches(raw)) return null
            runCatching {
                val paise = BigDecimal(raw.replace(",", "")).movePointRight(2)
                    .setScale(0, RoundingMode.UNNECESSARY).longValueExact()
                paise.takeIf { it > 0 }
            }.getOrNull() ?: return null
        }
        // Repeated title/body text can name the same amount twice. Distinct amounts
        // without a balance label are ambiguous: never guess a fee or another payment.
        if (amounts.distinct().size > 1) return null
        val amount = amounts.firstOrNull()
        val payee = payeePattern.find(text)?.groupValues?.getOrNull(1)
            ?.replace(endPayee, "")?.trim(' ', '.', '-', ',')?.takeIf { candidate ->
                candidate.isNotBlank() && !Regex("""\d{6,}""").containsMatchIn(candidate)
            }?.take(60)
        return ParsedUpiDebit(amount, payee)
    }

    /** No notification title/body is stored; identity is a hash for best-effort deduplication. */
    fun fingerprint(packageName: String, notificationKey: String, postedAt: Long, title: String, body: String): String {
        val normalized = "$title $body".trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ")
        val data = listOf(packageName, notificationKey, (postedAt / 60_000).toString(), normalized).joinToString("|")
        return MessageDigest.getInstance("SHA-256")
            .digest(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}

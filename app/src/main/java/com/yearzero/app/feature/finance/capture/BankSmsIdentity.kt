package com.yearzero.app.feature.finance.capture

import java.util.Locale

object BankSmsIdentity {
    const val SOURCE = "com.google.android.apps.messaging"
    private val previousReference = Regex(
        """\b(?:RRN|UTR|(?:UPI\s*)?Ref(?:erence)?(?:\s*(?:No|ID))?)\s*[.:#-]?\s*([A-Z0-9]{8,35})\b""",
        RegexOption.IGNORE_CASE
    )
    private val reference = Regex(
        """\b(?:RRN|UTR|(?:UPI\s*)?Ref(?:erence)?)\b(?:\s*[.:#-]?\s*(?:No|ID|Number)\b\.?)?\s*[.:#-]?\s*([A-Z0-9]{8,35})\b(?![A-Z0-9_/-])""",
        RegexOption.IGNORE_CASE
    )
    private val senderHeader = Regex("""^[A-Z]{2}-([A-Z0-9]{6})(?:-[A-Z])?$""")

    fun id(sender: String, body: String, time: Long): String {
        val ref = reference.findAll(body).map { it.groupValues[1] }
            .firstOrNull { value -> value.any(Char::isDigit) }
        val normalizedSender = sender.replace(Regex("""\p{Cf}"""), "").trim().uppercase(Locale.ROOT)
        // The network delivery prefix can change for the same bank; the bank's
        // six-character header and payment reference remain stable across sources.
        val bank = senderHeader.matchEntire(normalizedSender)?.groupValues?.get(1) ?: normalizedSender
        // Bank references identify a payment independently of notification / SMS delivery time.
        return if (ref != null) UpiNotificationParser.fingerprint(SOURCE, "bank-reference", 0L,
            bank, ref.uppercase(Locale.ROOT))
        else legacyId(sender, body, time)
    }

    /** Retained so an update does not re-import fingerprints saved by the old parser. */
    fun previousId(sender: String, body: String, time: Long): String {
        val ref = previousReference.find(body)?.groupValues?.get(1)
        return if (ref != null) UpiNotificationParser.fingerprint(SOURCE, "bank-reference", 0L,
            sender.trim().uppercase(Locale.ROOT), ref.uppercase(Locale.ROOT))
        else legacyId(sender, body, time)
    }
    fun legacyId(sender: String, body: String, time: Long): String =
        UpiNotificationParser.fingerprint(SOURCE, sender, time, sender, body)
}

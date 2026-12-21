package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.UpiNotificationParser
import org.junit.Assert.*
import org.junit.Test

class UpiNotificationParserTest {
    @Test fun acceptsBankSecurityFooterButRejectsActualSecretsAndPrompts() {
        assertEquals(12500L, UpiNotificationParser.parse("Bank debit",
            "Rs.125 debited from your account. Never share your OTP or PIN with anyone.")?.amountPaise)
        assertEquals(12500L, UpiNotificationParser.parse("Bank debit",
            "Rs.125 debited. Do not disclose your OTP.")?.amountPaise)
        assertNull(UpiNotificationParser.parse("Payment", "OTP 123456. Rs.125 debited"))
        assertNull(UpiNotificationParser.parse("Payment", "Rs.125 debited. Never share OTP 123456."))
    }

    @Test fun rejectsFutureAndNegatedDebits() {
        assertNull(UpiNotificationParser.parse("Mandate reminder", "Rs.500 will be debited tomorrow"))
        assertNull(UpiNotificationParser.parse("Payment update", "Rs.500 has not been debited"))
        assertNull(UpiNotificationParser.parse("Payment update", "Rs.500 not paid"))
        assertNull(UpiNotificationParser.parse("Payment update", "Rs.500 not yet debited"))
        assertNull(UpiNotificationParser.parse("Payment not completed", "Rs.500 to Cafe"))
        assertNull(UpiNotificationParser.parse("Payment will be completed", "Rs.500 to Cafe"))
        assertNull(UpiNotificationParser.parse("Payment reminder", "Rs.500 to be debited on Monday"))
    }

    @Test fun validatesWholeAmountWithoutRoundingOrMalformedGrouping() {
        assertNull(UpiNotificationParser.parse("Paid", "Rs.1.999 to Cafe"))
        assertNull(UpiNotificationParser.parse("Paid", "Rs.1.99.9 to Cafe"))
        assertNull(UpiNotificationParser.parse("Paid", "Rs.1..99 to Cafe"))
        assertNull(UpiNotificationParser.parse("Paid", "Rs.1e3 to Cafe"))
        assertNull(UpiNotificationParser.parse("Paid", "Rs.50k to Cafe"))
        assertNull(UpiNotificationParser.parse("Paid", "Rs.1,2,3 to Cafe"))
        assertNull(UpiNotificationParser.parse("Paid", "Rs.0 to Cafe"))
        assertNull(UpiNotificationParser.parse("Paid", "Rs.999999999999999999999 to Cafe"))
        assertEquals(12345678L, UpiNotificationParser.parse("Paid", "Rs.1,23,456.78 to Cafe")?.amountPaise)
        assertEquals(12345678L, UpiNotificationParser.parse("Paid", "Rs.123,456.78 to Cafe")?.amountPaise)
        assertEquals(12500L, UpiNotificationParser.parse("Paid", "Rs.125, to Cafe")?.amountPaise)
    }

    @Test fun ignoresBalanceEvenWhenItIsCloserToDebitVerb() {
        assertEquals(50000L, UpiNotificationParser.parse("Bank alert",
            "INR 500.00 on 08-Nov-2026 at Campus Cafe has been debited. Avl bal INR 9999.00")?.amountPaise)
        assertEquals(50000L, UpiNotificationParser.parse("Bank alert",
            "Rs.500 on 08-Nov-2026 has been debited. Available limit: Rs.9999")?.amountPaise)
    }

    @Test fun neverParsesAnAmountTruncatedAtOldLengthLimit() {
        val prefix = "Paid " + "x".repeat(588) + " Rs."
        assertEquals(12345600L, UpiNotificationParser.parse("", prefix + "123456 to Cafe")?.amountPaise)
    }

    @Test fun rejectsSensitiveWordsBeyondParsingLimit() {
        assertNull(UpiNotificationParser.parse("Payment sent", "Sent Rs.1 " + "x".repeat(700) + " OTP 123456"))
    }
    @Test fun parsesSuccessfulPaymentInRupees() {
        val parsed = UpiNotificationParser.parse("Payment update", "You paid ₹1,250.50 to Campus Cafe")
        assertNotNull(parsed)
        assertEquals(125050L, parsed?.amountPaise)
        assertEquals("Campus Cafe", parsed?.payee)
    }

    @Test fun parsesInrAndRsAmounts() {
        assertEquals(3500L, UpiNotificationParser.parse("Sent INR 35 to Anna", "")?.amountPaise)
        assertEquals(79900L, UpiNotificationParser.parse("Account debited", "Rs.799 was debited")?.amountPaise)
    }

    @Test fun rejectsNonOutgoingOrUnsuccessfulNotifications() {
        assertNull(UpiNotificationParser.parse("Payment received", "You received ₹500"))
        assertNull(UpiNotificationParser.parse("Payment failed", "Failed to pay ₹400"))
        assertNull(UpiNotificationParser.parse("Payment request", "Request to pay ₹200"))
        assertNull(UpiNotificationParser.parse("Refund processed", "₹150 refunded for your paid order"))
        assertNull(UpiNotificationParser.parse("Cashback", "₹10 cashback for ₹100 paid"))
    }

    @Test fun allowsAmountMissingSoUserCanEnterIt() {
        val parsed = UpiNotificationParser.parse("Transfer sent", "Payment was sent to a shop")
        assertNotNull(parsed)
        assertNull(parsed?.amountPaise)
    }

    @Test fun recognizesSuccessfulPaymentWordingWithAmount() {
        assertEquals(12500L,
            UpiNotificationParser.parse("Payment successful", "₹125 to Cafe")?.amountPaise)
        assertEquals(8400L,
            UpiNotificationParser.parse("Google Pay", "Transaction of INR 84 completed")?.amountPaise)
        assertNull(UpiNotificationParser.parse("Payment successful", "Open Google Pay for details"))
        assertNull(UpiNotificationParser.parse("Payment received successfully", "₹125 from Anna"))
    }

    @Test fun matchingEventHasSameHashButDifferentMinuteDiffers() {
        val a = UpiNotificationParser.fingerprint("app", "key", 60_000L, "Paid", "₹25 to Cafe")
        val b = UpiNotificationParser.fingerprint("app", "key", 60_200L, "Paid", "₹25 to Cafe")
        val c = UpiNotificationParser.fingerprint("app", "key", 120_000L, "Paid", "₹25 to Cafe")
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertEquals(64, a.length)
    }
}

package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.BankNotificationParser
import org.junit.Assert.*
import org.junit.Test

class BankNotificationParserTest {
    @Test fun identifiesInvestmentAndDebtHintsWithoutGuessingOthers() {
        assertEquals("INVESTMENT", BankNotificationParser.debitPurpose("SIP instalment debited"))
        assertEquals("DEBT", BankNotificationParser.debitPurpose("EMI of Rs.200 debited"))
        assertNull(BankNotificationParser.debitPurpose("Rs.200 debited at a shop"))
    }
    @Test fun bankCreditGoesToIncomeReviewOnlyWithClearAmount() {
        assertEquals(100L, BankNotificationParser.parseCredit("VM-INDBNK-S",
            "Your A/c is credited with Rs.1.00. Avl Bal Rs.200.00")?.amountPaise)
        assertNull(BankNotificationParser.parseCredit("VM-INDBNK-S", "Your A/c is credited with cashback Rs.1.00"))
        assertNull(BankNotificationParser.parseCredit("Friend", "Rs.1.00 credited"))
        assertNull(BankNotificationParser.parseCredit("VM-INDBNK-S", "OTP 123456, Rs.1.00 credited"))
        assertNull(BankNotificationParser.parseCredit("VM-INDBNK-S", "Your account credited. Avl Bal Rs.200.00"))
        assertNull(BankNotificationParser.parseCredit("VM-INDBNK-S", "Your account credited Rs.1.999"))
        assertNull(BankNotificationParser.parseAvailableBalance("Avl Bal Rs.1,23"))
        assertEquals(20000L, BankNotificationParser.parseAvailableBalance("Rs.1.00 debited. Avl Bal Rs.200.00"))
    }
    @Test fun axisEmailPreviewNeedsBankDebitAndAmount() {
        assertEquals(12500L, BankNotificationParser.parseAxisEmail("Axis Bank",
            "Your account was debited by INR 125.00 at a shop")?.amountPaise)
        assertNull(BankNotificationParser.parseAxisEmail("Random sender", "INR 125.00 debited"))
        assertNull(BankNotificationParser.parseAxisEmail("Axis Bank", "INR 125.00 credited"))
        assertNull(BankNotificationParser.parseAxisEmail("Axis Bank", "OTP 123456. INR 125.00 debited"))
    }
    @Test fun handlesMultilineAndFormattingCharacters() {
        assertEquals(100L, BankNotificationParser.parse("\u200eVM-INDBNK-S",
            "Sent Rs.1.00\nfrom A/c *0000")?.amountPaise)
        assertEquals(100L, BankNotificationParser.parse("VM-INDBNK-S",
            "Rs.1.00 debi\u200bted from A/c *0000")?.amountPaise)
    }

    @Test fun capturesSentFromAccountBankWording() {
        assertEquals(100L, BankNotificationParser.parse("VM-INDBNK-S",
            "Sent Rs.1.00 from A/c *0000 on 06-11-26 to a recipient")?.amountPaise)
        assertNull(BankNotificationParser.parse("VM-INDBNK-S", "Sent Rs.1.00 cashback offer"))
        assertNull(BankNotificationParser.parse("VM-INDBNK-S", "Sent OTP for account payment Rs.1.00"))
        assertNull(BankNotificationParser.parse("VM-INDBNK-S", "Received Rs.1.00 in A/c *0000"))
    }
    @Test fun excludesIncomingSentToYourAccount() {
        assertNull(BankNotificationParser.parse("VM-INDBNK-S", "Rs.1.00 sent to your A/c *0000"))
        assertEquals(100L, BankNotificationParser.parse("VM-INDBNK-S",
            "Sent Rs.1.00 from A/c *0000. Avl balance Rs.500.00")?.amountPaise)
    }
    @Test fun capturesBankDebitOnly() {
        assertEquals(100L, BankNotificationParser.parse("AX-AXISBK-S", "INR 1.00 debited from your account")?.amountPaise)
        assertNull(BankNotificationParser.parse("VM-INDBNK-S", "Your account is credited with Rs.1.00"))
        assertNull(BankNotificationParser.parse("Friend", "INR 1.00 debited"))
        assertNull(BankNotificationParser.parse("AX-AXISBK-S", "OTP 123456. INR 1.00 debited"))
        assertNull(BankNotificationParser.parse("AX-AXISBK-S", "Payment failed. INR 1.00 debited"))
    }
}

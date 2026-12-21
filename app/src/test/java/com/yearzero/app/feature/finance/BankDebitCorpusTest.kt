package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.BankNotificationParser
import com.yearzero.app.feature.finance.capture.UpiNotificationParser
import org.junit.Assert.*
import org.junit.Test

/** Fabricated messages exercising wording families; no real customer SMS or identifiers. */
class BankDebitCorpusTest {
    private data class Example(val sender: String, val text: String, val paise: Long)

    @Test fun recognizesCompletedDebitWordingWithBalancesAndMaskedAccounts() {
        val examples = listOf(
            Example("VM-INDBNK-S", "Sent Rs.75.00 from A/c *0000 on 08-11-26 to Example Cafe. UPI Ref.No:111111111111", 7500L),
            Example("AX-AXISBK-S", "INR 125.50 debited from A/c no. XX0000. Avl Bal INR 4,000.00", 12550L),
            Example("AD-SBIINB-S", "Dear customer, your A/C XX0000 is debited by Rs.250 on 08Nov26. Available balance Rs.9,000", 25000L),
            Example("JD-HDFCBK-S", "Rs.149.00 spent on HDFC Bank Card xx0000 at EXAMPLE CAFE. Available limit: Rs.20,000", 14900L),
            Example("VM-ICICIB-S", "Txn of INR 90.00 using debit card XX0000 at EXAMPLE STORE is successful. Avl bal: INR 3000", 9000L),
            Example("AD-PNBSMS-S", "Rs.500 withdrawn from your account XX0000 at ATM. Avl bal Rs.1500", 50000L),
            Example("VM-CANBNK-S", "INR 60 transferred from A/c XX0000 via UPI. Balance: INR 4500", 6000L),
            Example("VM-INDBNK-S", "A/c *0000 debited Rs.80.00. Never share your OTP or PIN with anyone.", 8000L)
        )
        examples.forEach { example ->
            val result = BankNotificationParser.parse(example.sender, example.text)
            assertEquals(example.sender, example.paise, result?.amountPaise)
            assertNull("Bank account details must not become a payee", result?.payee)
        }
    }

    @Test fun rejectsAmbiguousMultipleAmountsRatherThanSelectingFeeOrAnotherPayment() {
        listOf(
            "Rs.100 paid to Cafe and Rs.50 paid to Shop",
            "Your A/c debited Rs.200 with charges Rs.5",
            "Rs.75 spent on card at Cafe. Total today Rs.300",
            "Txn of INR 90 using debit card was successful. Service fee INR 2"
        ).forEach { text -> assertNull(text, BankNotificationParser.parse("AX-AXISBK-S", text)) }
        assertEquals(7500L, UpiNotificationParser.parse("Paid Rs.75", "You paid INR 75.00 to Cafe")?.amountPaise)
    }

    @Test fun rejectsUnconfirmedIncomingAndCredentialMessagesInExpandedWording() {
        listOf(
            "Rs.500 will be withdrawn from your account tomorrow",
            "Rs.50 will not be debited from your account",
            "Rs.50 was not debited from your account",
            "If Rs.50 debited from your account, contact support",
            "If your account was debited Rs.50, please contact support",
            "Rs.500 not transferred from your account",
            "Rs.500 transferred to your account XX0000",
            "Txn of INR 90 using debit card is pending",
            "Txn of INR 90 using debit card failed",
            "Request to pay Rs.75 from your account",
            "OTP 123456 to withdraw Rs.500 from your account",
            "Rs.75 can be spent on Bank Card with this offer",
            "Rs.75 debited and refunded to your account",
            "Rs.75 credited to your account",
            "Rs.75 spent at Example Cafe"
        ).forEach { text -> assertNull(text, BankNotificationParser.parse("AX-AXISBK-S", text)) }
        assertNull(UpiNotificationParser.parse("Bank transfer", "Rs.500 transferred to your account"))
    }

    @Test fun preservesConfirmedDebitBeforeConditionalSecurityFooterAndZeroBalance() {
        assertEquals(5000L, BankNotificationParser.parse("AX-AXISBK-S",
            "Rs.50 debited from account XX0000. Balance Rs.0.00. If not you, contact support.")?.amountPaise)
        assertNull(UpiNotificationParser.parse("Payment advice", "If payment successful for Rs.50, check your account"))
    }
}

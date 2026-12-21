package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.BankSmsIdentity
import org.junit.Assert.*
import org.junit.Test

class BankSmsIdentityTest {
    @Test fun referenceSurvivesDeliveryDelayAndSenderTransportChanges() {
        val first = BankSmsIdentity.id("VM-INDBNK-S", "Sent Rs.50 from A/c *0000. UPI Ref.No:123456789012", 60_000L)
        val notification = BankSmsIdentity.id("AX-INDBNK", "Sent Rs.50 from A/c *0000. Ref No. 123456789012", 240_000L)
        val inbox = BankSmsIdentity.id("\u200eVM-INDBNK-S", "Sent Rs.50 from A/c *0000. UTR:123456789012", 300_000L)
        assertEquals(first, notification)
        assertEquals(first, inbox)
    }

    @Test fun separateReferencesAndBanksStaySeparateEvenWithSameAmount() {
        val first = BankSmsIdentity.id("VM-INDBNK-S", "Rs.50 debited. Ref:123456789012", 60_000L)
        assertNotEquals(first, BankSmsIdentity.id("VM-INDBNK-S", "Rs.50 debited. Ref:123456789013", 60_000L))
        assertNotEquals(first, BankSmsIdentity.id("AX-AXISBK-S", "Rs.50 debited. Ref:123456789012", 60_000L))
    }

    @Test fun unknownReferenceTextUsesContentIdentityInsteadOfCollapsingPayments() {
        val body = "Rs.50 debited. Reference unavailable"
        assertEquals(BankSmsIdentity.legacyId("VM-INDBNK-S", body, 60_000L),
            BankSmsIdentity.id("VM-INDBNK-S", body, 60_000L))
        assertNotEquals(BankSmsIdentity.id("VM-INDBNK-S", body, 60_000L),
            BankSmsIdentity.id("VM-INDBNK-S", body, 240_000L))
    }

    @Test fun referenceLabelMustBeACompleteWord() {
        val body = "Rs.50 debited. Refresh20261108 to see balance"
        assertEquals(BankSmsIdentity.legacyId("VM-INDBNK-S", body, 60_000L),
            BankSmsIdentity.id("VM-INDBNK-S", body, 60_000L))
        assertNotEquals(BankSmsIdentity.id("VM-INDBNK-S", body, 60_000L),
            BankSmsIdentity.id("VM-INDBNK-S", body, 240_000L))
    }

    @Test fun unsupportedCompositeReferencesDoNotCollapseToCommonPrefix() {
        val first = "Rs.50 debited. Ref:123456789012-01"
        val second = "Rs.50 debited. Ref:123456789012-02"
        assertEquals(BankSmsIdentity.legacyId("VM-INDBNK-S", first, 60_000L),
            BankSmsIdentity.id("VM-INDBNK-S", first, 60_000L))
        assertNotEquals(BankSmsIdentity.id("VM-INDBNK-S", first, 60_000L),
            BankSmsIdentity.id("VM-INDBNK-S", second, 60_000L))
    }

    @Test fun keepsPreviousIdentityAvailableForUpgradeDeduplication() {
        val body = "Rs.50 debited. Ref:123456789012"
        assertNotEquals(BankSmsIdentity.id("VM-INDBNK-S", body, 60_000L),
            BankSmsIdentity.previousId("VM-INDBNK-S", body, 60_000L))
        assertEquals(BankSmsIdentity.previousId("VM-INDBNK-S", body, 60_000L),
            BankSmsIdentity.previousId("VM-INDBNK-S", body, 240_000L))
    }
}

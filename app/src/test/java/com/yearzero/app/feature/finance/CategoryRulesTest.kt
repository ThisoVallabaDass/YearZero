package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.domain.CategoryRules
import com.yearzero.app.feature.finance.capture.BankNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryRulesTest {
    @Test fun petrolPumpsMapToFuel() {
        listOf("HPCL PETROL PUMP", "Indian Oil", "BPCL Fuel Station", "Jio-BP Pulse", "Shell India", "diesel").forEach {
            assertEquals(it, "expense_fuel", CategoryRules.suggest(it))
        }
    }

    @Test fun fuelBeatsGenericTelecomJio() {
        assertEquals("expense_fuel", CategoryRules.suggest("Jio BP Mobility"))
        assertEquals("expense_bills", CategoryRules.suggest("Jio Recharge"))
    }

    @Test fun commonMerchants() {
        assertEquals("expense_food", CategoryRules.suggest("SWIGGY"))
        assertEquals("expense_groceries", CategoryRules.suggest("BigBasket"))
        assertEquals("expense_transport", CategoryRules.suggest("Uber India"))
        assertEquals("expense_shopping", CategoryRules.suggest("Amazon Pay"))
    }

    @Test fun unknownOrBlankIsNotGuessed() {
        assertNull(CategoryRules.suggest("Ramesh Kumar"))
        assertNull(CategoryRules.suggest(""))
        assertNull(CategoryRules.suggest(null))
    }

    @Test fun merchantIsExtractedFromBankSms() {
        val sms = "Rs 500.00 debited from A/c no. XX1234 on 12-12-26 18:20:11 to HPCL PETROL PUMP. UPI Ref 6123456789."
        assertEquals("HPCL PETROL PUMP", BankNotificationParser.merchantText(sms))
        val upiPath = "Debited INR 300.00 UPI/P2M/612345678901/Shell India Info: payment"
        assertEquals("Shell India", BankNotificationParser.merchantText(upiPath))
    }

    @Test fun accountNumberIsNeverTreatedAsMerchant() {
        val sms = "Rs 80 debited from your a/c XX1234 on 01-01-27. Avl bal Rs 1000."
        assertNull(BankNotificationParser.merchantText(sms))
    }

    @Test fun learnedKeyIgnoresNumbersAndNoise() {
        assertEquals("hpcl petrol", FinancePreferences.payeeKey("HPCL PETROL PUMP 4412"))
        assertEquals("ramesh kumar", FinancePreferences.payeeKey("UPI to Ramesh Kumar"))
        assertNull(FinancePreferences.payeeKey("12"))
        assertNull(FinancePreferences.payeeKey(null))
    }
}

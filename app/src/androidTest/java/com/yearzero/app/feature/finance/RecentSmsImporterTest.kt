package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.BankSmsIdentity
import com.yearzero.app.feature.finance.capture.RecentSmsImporter
import com.yearzero.app.feature.finance.capture.SmsImportResult
import com.yearzero.app.feature.finance.capture.CaptureRepository
import android.database.MatrixCursor
import android.provider.Telephony
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecentSmsImporterTest {
    @Test fun stableReferenceDeduplicatesSourcesButKeepsDistinctPayments() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YearZeroDatabase::class.java).build()
        val repo = FinanceRepository(db)
        val capture = CaptureRepository(db, repo)
        try {
            assertNotNull(capture.enqueueBankSms("VM-INDBNK-S", "Rs.50 debited. UPI Ref.No:123456789012", 60_000L, 5000L))
            assertNull(capture.enqueueBankSms("AX-INDBNK", "Rs.50 debited. Ref No. 123456789012", 240_000L, 5000L))
            assertNotNull(capture.enqueueBankSms("VM-INDBNK-S", "Rs.50 debited. Ref:123456789013", 240_000L, 5000L))
            assertEquals(2, capture.pendingUpi.first().size)
        } finally { db.close() }
    }

    @Test fun existingReferenceFingerprintIsNotReimportedAfterUpgrade() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YearZeroDatabase::class.java).build()
        val repo = FinanceRepository(db)
        val capture = CaptureRepository(db, repo)
        val body = "Rs.50 debited. Ref:123456789012"
        try {
            capture.enqueueUpi(PendingUpiEntity(id = BankSmsIdentity.previousId("VM-INDBNK-S", body, 60_000L),
                sourcePackage = BankSmsIdentity.SOURCE, amountPaise = 5000L, payee = null, occurredAtEpochMillis = 60_000L))
            assertNull(capture.enqueueBankSms("VM-INDBNK-S", body, 240_000L, 5000L))
            assertEquals(1, capture.pendingUpi.first().size)
        } finally { db.close() }
    }

    @Test fun limitsToTenClassifiesCreditsAndDoesNotDuplicateOnRetry() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YearZeroDatabase::class.java).build()
        val repo = FinanceRepository(db)
        val capture = CaptureRepository(db, repo)
        fun cursor() = MatrixCursor(arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)).apply {
            addRow(arrayOf("VM-INDBNK-S", "Sent Rs.1.00 from A/c *0000", 100000L))
            addRow(arrayOf("VM-INDBNK-S", "Your account credited Rs.1.00", 99000L))
            repeat(8) { addRow(arrayOf("Other", "Ordinary message", 98000L - it)) }
            addRow(arrayOf("AX-AXISBK-S", "INR 99.00 debited", 1000L))
        }
        try {
            val result = cursor().use { RecentSmsImporter.importCursor(it, capture) }
            assertEquals(SmsImportResult(10, 2, 0, 1, 8), result)
            assertEquals(2, capture.pendingUpi.first().size)
            val retry = cursor().use { RecentSmsImporter.importCursor(it, capture) }
            assertEquals(SmsImportResult(10, 0, 2, 1, 8), retry)
            assertEquals(2, capture.pendingUpi.first().size)
        } finally { db.close() }
    }
}

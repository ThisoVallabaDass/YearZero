package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.backup.BackupCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BackupCodecTest {
    @Test fun roundTripAndTamperDetection() {
        val data = "private ledger".toByteArray()
        val blob = BackupCodec.encrypt(data, "a strong passphrase")
        assertFalse(blob.asList().windowed(data.size).any { it == data.asList() })
        assertArrayEquals(data, BackupCodec.decrypt(blob, "a strong passphrase"))
        val changed = blob.clone().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        assertFails { BackupCodec.decrypt(changed, "a strong passphrase") }
        assertFails { BackupCodec.decrypt(blob, "wrong passphrase") }
    }

    private fun assertFails(block: () -> Unit) {
        try { block(); throw AssertionError("Expected failure") } catch (expected: IllegalArgumentException) { }
    }
}

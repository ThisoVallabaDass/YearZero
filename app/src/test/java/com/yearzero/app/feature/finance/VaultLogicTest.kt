package com.yearzero.app.feature.finance

import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.feature.finance.backup.BackupFormat
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.AccountType
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.CsvExport
import com.yearzero.app.feature.finance.lock.PinHash
import com.yearzero.app.feature.nila.NilaChat
import com.yearzero.app.feature.nila.data.NilaMessageEntity
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultLogicTest {
    private fun backup(version: Int, vararg tables: Pair<String, String>, skip: Set<String> = emptySet()): String {
        val given = tables.toMap()
        return "{\"schemaVersion\":$version," +
            BackupFormat.TABLES.filter { it !in skip }.joinToString(",") { "\"$it\":${given[it] ?: "[]"}" } + "}"
    }

    private val account = """[{"id":"a","name":"Bank \/ UPI ₹","type":"BANK","openingBalancePaise":9007199254740993,"isArchived":0,"note":null}]"""

    @Test
    fun readsMoneyOsJsonExactly() {
        // org.json escapes "/", and paise must not lose precision by passing through a double.
        val row = BackupFormat.read(backup(7, "accounts" to account)).getValue("accounts").single()
        assertEquals("Bank / UPI ₹", row["name"])
        assertEquals(9007199254740993L, row["openingBalancePaise"])
        assertTrue(row.containsKey("note") && row["note"] == null)
    }

    @Test
    fun olderBackupsHaveNoCheckpoints() {
        listOf(4, 5).forEach { assertTrue(BackupFormat.read(backup(it, skip = setOf("balance_checkpoints"))).getValue("balance_checkpoints").isEmpty()) }
        assertThrows(IllegalArgumentException::class.java) { BackupFormat.read(backup(6, skip = setOf("balance_checkpoints"))) }
    }

    @Test
    fun writingAndReadingGivesTheSameRows() {
        val tables = BackupFormat.read(backup(7, "accounts" to account))
        assertEquals(tables, BackupFormat.read(BackupFormat.write(tables)))
    }

    @Test
    fun damagedBackupsAreRejected() {
        listOf(
            "not json", "[]", "{}", backup(3), backup(8), backup(7, skip = setOf("transactions")),
            backup(7, "accounts" to """[{"id":"a","type":"PIGGY"}]"""),
            backup(7, "accounts" to """[{"id":"a","type":null}]"""),
            backup(7, "accounts" to """[{"id":"a","openingBalancePaise":1.5}]"""),
            backup(7, "accounts" to """[{"id":["a"]}]"""),
            backup(7, "accounts" to "[{}]"), backup(7, "accounts" to "[1]")
        ).forEach { text -> assertThrows(text.take(60), IllegalArgumentException::class.java) { BackupFormat.read(text) } }
    }

    @Test
    fun pinIsCheckedWithoutBeingStored() {
        val stored = PinHash.create("4821")
        assertFalse("4821" in stored)
        assertTrue(PinHash.matches("4821", stored))
        assertFalse(PinHash.matches("4822", stored))
        assertFalse(PinHash.matches("4821", "broken"))
        listOf("123", "1234567890123", "12a4", "").forEach { assertFalse(PinHash.isValid(it)) }
    }

    @Test
    fun csvIsReadableAndCannotRunFormulas() {
        val tx = TransactionEntity("t1", TransactionType.EXPENSE, 12_550, "a", note = "=HYPERLINK(\"x\")", occurredAtEpochMillis = 0)
        val lines = CsvExport.of(listOf(tx), listOf(AccountEntity("a", "Bank, main", AccountType.BANK)), emptyList(), ZoneOffset.UTC).trim().lines()
        assertEquals("date,time,type,amount,account,to_account,category,note,source,id", lines[0])
        assertEquals("\"1970-01-01\",\"00:00\",\"EXPENSE\",\"125.50\",\"Bank, main\",\"\",\"\",\"'=HYPERLINK(\"\"x\"\")\",\"MANUAL\",\"t1\"", lines[1])
    }

    @Test
    fun onlyKnownVaultScreensCanBeOpenedFromOutside() {
        assertTrue(OpenTab.isVaultScreen(OpenTab.review("0a1b2c-ff")))
        assertTrue(OpenTab.isVaultScreen(OpenTab.VAULT_REVIEW))
        assertTrue(OpenTab.isVaultScreen(OpenTab.VAULT_BILLS))
        listOf("vault_backup", "vault_review?payment=", "vault_review?payment=a/b", "vault_review/x", "vault").forEach {
            assertFalse(it, OpenTab.isVaultScreen(it))
        }
    }

    @Test
    fun offlineRepliesNeverReachAnAiProvider() {
        fun message(fromUser: Boolean, footer: String) = NilaMessageEntity(threadId = 1, fromUser = fromUser, text = "2 impulse slips", footer = footer, sentAtMillis = 0)
        assertFalse("impulse" in NilaChat.sendable(message(false, "Offline · no key")))
        assertEquals("2 impulse slips", NilaChat.sendable(message(false, "Gemini")))
        assertEquals("2 impulse slips", NilaChat.sendable(message(true, "")))
    }
}

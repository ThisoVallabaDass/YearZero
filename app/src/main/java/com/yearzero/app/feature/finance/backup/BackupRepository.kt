package com.yearzero.app.feature.finance.backup

import android.database.Cursor
import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.finance.FinancePreferences
import com.yearzero.app.feature.finance.data.AccountType
import com.yearzero.app.feature.finance.data.AssetType
import com.yearzero.app.feature.finance.data.CategoryType
import com.yearzero.app.feature.finance.data.LiabilityType
import com.yearzero.app.feature.finance.data.PendingUpiStatus
import com.yearzero.app.feature.finance.data.TransactionSource
import com.yearzero.app.feature.finance.data.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

typealias BackupRow = Map<String, Any?>

/** What a restore put in place, so it can be compared with the app the backup came from. */
data class RestoreSummary(val accounts: Int, val transactions: Int, val waiting: Int, val planned: Int)

/**
 * The JSON inside a `.mosb` file. It is the format Money OS 0.12 writes, so backups move between
 * the two apps. Table and column names are part of that format: do not rename them.
 */
object BackupFormat {
    const val VERSION = 7
    private val SUPPORTED = 4..VERSION
    private const val CHECKPOINTS = "balance_checkpoints"

    /** Parents before children, so foreign keys hold while inserting. */
    val TABLES = listOf(
        "accounts", "categories", "savings_goals", "assets", "liabilities", "transactions", "pending_upi",
        "budgets", "goal_contributions", "recurring_bills", "net_worth_snapshots", CHECKPOINTS
    )

    /** A value outside these would be stored happily, then crash every later read. */
    private val ALLOWED = mapOf(
        "accounts.type" to AccountType.entries, "categories.type" to CategoryType.entries,
        "transactions.type" to TransactionType.entries, "transactions.source" to TransactionSource.entries,
        "pending_upi.type" to TransactionType.entries, "pending_upi.status" to PendingUpiStatus.entries,
        "assets.type" to AssetType.entries, "liabilities.type" to LiabilityType.entries
    ).mapValues { (_, values) -> values.map { it.name }.toSet() }

    fun write(tables: Map<String, List<BackupRow>>): String = JsonObject(
        mapOf<String, JsonElement>("schemaVersion" to JsonPrimitive(VERSION)) + TABLES.associateWith { table ->
            JsonArray(tables.getValue(table).map { row -> JsonObject(row.mapValues { (_, value) -> element(value) }) })
        }
    ).toString()

    private fun element(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Long -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        else -> error("Unsupported backup column")
    }

    fun read(text: String): Map<String, List<BackupRow>> {
        val root = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrElse { damaged() }
        val version = (root["schemaVersion"] as? JsonPrimitive)?.longOrNull ?: damaged()
        require(version in SUPPORTED) { "This backup is from an unsupported version (schema $version)." }
        return TABLES.associateWith { table ->
            if (table == CHECKPOINTS && version < 6) emptyList()
            else (root[table] as? JsonArray ?: damaged()).map { row(table, it) }
        }
    }

    private fun row(table: String, element: JsonElement): BackupRow {
        val row = (element as? JsonObject ?: damaged()).mapValues { (_, value) ->
            when {
                value is JsonNull -> null
                value is JsonPrimitive && value.isString -> value.content
                value is JsonPrimitive -> value.longOrNull ?: damaged()
                else -> damaged()
            }
        }
        if (row.isEmpty()) damaged()
        row.forEach { (column, value) -> ALLOWED["$table.$column"]?.let { if (value !in it) damaged() } }
        return row
    }

    fun damaged(): Nothing = throw IllegalArgumentException("This backup is damaged. Nothing was changed.")
}

/** Passphrase-encrypted export and restore. Plaintext only ever exists in memory. */
class BackupRepository(private val db: YearZeroDatabase, private val prefs: FinancePreferences) {

    suspend fun export(passphrase: String): ByteArray = withContext(Dispatchers.IO) {
        val tables = db.withTransaction {
            val sqlite = db.openHelper.writableDatabase
            BackupFormat.TABLES.associateWith { table ->
                sqlite.query("SELECT * FROM `$table`").use { cursor ->
                    buildList { while (cursor.moveToNext()) add(cursor.row()) }
                }
            }
        }
        BackupCodec.encrypt(BackupFormat.write(tables).toByteArray(Charsets.UTF_8), passphrase)
    }

    private fun Cursor.row(): BackupRow = (0 until columnCount).associate { i ->
        getColumnName(i) to when (getType(i)) {
            Cursor.FIELD_TYPE_NULL -> null
            Cursor.FIELD_TYPE_INTEGER -> getLong(i)
            Cursor.FIELD_TYPE_STRING -> getString(i)
            else -> error("Unsupported backup column")
        }
    }

    /** Replaces everything in the Vault, or changes nothing at all if any row is wrong. */
    suspend fun restore(blob: ByteArray, passphrase: String): RestoreSummary = withContext(Dispatchers.IO) {
        require(blob.size <= MAX_BYTES) { "This backup is too large." }
        val tables = BackupFormat.read(BackupCodec.decrypt(blob, passphrase).toString(Charsets.UTF_8))
        try {
            db.withTransaction {
                val sqlite = db.openHelper.writableDatabase
                BackupFormat.TABLES.asReversed().forEach { sqlite.execSQL("DELETE FROM `$it`") }
                BackupFormat.TABLES.forEach { table ->
                    val known = sqlite.query("PRAGMA table_info(`$table`)").use { cursor ->
                        buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
                    }
                    tables.getValue(table).forEach { row ->
                        if (!known.containsAll(row.keys)) BackupFormat.damaged()
                        val columns = row.keys.joinToString(",") { "`$it`" }
                        val marks = row.keys.joinToString(",") { "?" }
                        sqlite.execSQL("INSERT INTO `$table` ($columns) VALUES ($marks)", row.values.toTypedArray())
                    }
                }
            }
        } catch (_: SQLiteException) {
            BackupFormat.damaged()
        }
        db.invalidationTracker.refreshAsync()
        relearnMerchants()
        fun count(vararg names: String) = names.sumOf { tables.getValue(it).size }
        RestoreSummary(
            accounts = count("accounts"), transactions = count("transactions"),
            waiting = tables.getValue("pending_upi").count { it["status"] == PendingUpiStatus.PENDING.name },
            planned = count("budgets", "savings_goals", "recurring_bills", "assets", "liabilities")
        )
    }

    /** Learned merchants are not part of the file, but confirmed payments still name them. */
    private suspend fun relearnMerchants() {
        db.transactions().observeAll().first().asReversed().forEach { tx ->
            val category = tx.categoryId
            if (tx.source == TransactionSource.UPI_NOTIFICATION && tx.type == TransactionType.EXPENSE &&
                category != null && tx.note.startsWith(PAID_TO)) prefs.learn(tx.note.removePrefix(PAID_TO), category)
        }
    }

    companion object {
        const val MAX_BYTES = 50_000_000
        private const val PAID_TO = "Paid to "
    }
}

package com.yearzero.app.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Enforces Architecture.md principle 4: the finance module must never touch the network.
 * The whole APK holds INTERNET (for learning and AI), so this check is what keeps money data offline.
 * It runs in :app:testDebugUnitTest and fails the build on any forbidden reference.
 */
class FinanceNetworkIsolationTest {

    @Test
    fun financeModuleHasNoNetworkReferences() {
        val financeDir = File(System.getProperty("user.dir"), "src/main/java/com/yearzero/app/feature/finance")
        val violations = if (financeDir.exists()) {
            financeDir.walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
                .flatMap { file -> findViolations(file.readText()).map { "${file.relativeTo(financeDir)}: $it" } }
                .toList()
        } else {
            emptyList()
        }
        assertTrue("Finance must stay offline. Forbidden references:\n" + violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun scannerCatchesImportsAndFullyQualifiedUse() {
        val sample = """
            import okhttp3.OkHttpClient
            import com.yearzero.app.core.network.LlmRouter
            val u = java.net.URL("https://example.com")
            import com.yearzero.app.core.database.YearZeroDatabase
        """.trimIndent()
        assertEquals(listOf("okhttp3.", "com.yearzero.app.core.network.", "java.net."), findViolations(sample))
    }

    companion object {
        private val FORBIDDEN = Regex(
            """\b(okhttp3\.|java\.net\.|javax\.net\.|android\.net\.http\.|com\.yearzero\.app\.core\.network\.)"""
        )

        fun findViolations(source: String): List<String> = FORBIDDEN.findAll(source).map { it.value }.toList()
    }
}

package com.yearzero.app.core.network

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yearzero.app.core.security.SecretVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aiDataStore: DataStore<Preferences> by preferencesDataStore(name = "ai")

/** In the canonical Auto order (Architecture.md 1.3). */
enum class AiProvider(
    val label: String, val defaultModel: String, val needsKey: Boolean,
    /** Asked with the same key when the first model is busy, over its own free limit, or retired. */
    val backupModel: String? = null
) {
    OLLAMA("Ollama (your PC)", "qwen2.5:7b", false),
    GEMINI("Gemini", "gemini-flash-lite-latest", true, backupModel = "gemini-3.1-flash-lite"),
    OPENROUTER("OpenRouter", "openrouter/free", true),
    GROQ("Groq", "openai/gpt-oss-20b", true),
    SARVAM("Sarvam", "sarvam-105b", true)
}

/** Network permission for AI is independent of stored credentials and provider preference. */
enum class AiMode(val label: String) {
    OFFLINE("Offline"), PRIVATE("Private AI"), CONNECTED("Connected AI")
}

data class AiConfig(
    /** Null = Auto: try each configured provider in order. */
    val provider: AiProvider? = null,
    /** e.g. http://192.168.1.5:11434; blank = not used. */
    val ollamaUrl: String = "",
    val models: Map<AiProvider, String> = emptyMap(),
    val withKey: Set<AiProvider> = emptySet(),
    val mode: AiMode = AiMode.OFFLINE,
    /** Whether cloud Nila may see the day's numbers and the current chat. Null = not asked yet, treated as no. */
    val shareDay: Boolean? = null
) {
    fun modelFor(p: AiProvider): String = models[p]?.takeIf { it.isNotBlank() } ?: p.defaultModel

    /** The models to try for [p], in order. */
    fun modelsFor(p: AiProvider): List<String> = listOfNotNull(modelFor(p), p.backupModel).distinct()

    fun isConfigured(p: AiProvider): Boolean = if (p.needsKey) p in withKey else ollamaUrl.isNotBlank()

    /** The providers to try, in order. */
    fun route(): List<AiProvider> = when (mode) {
        AiMode.OFFLINE -> emptyList()
        AiMode.PRIVATE -> listOf(AiProvider.OLLAMA).filter(::isConfigured)
        AiMode.CONNECTED -> (provider?.let(::listOf) ?: AiProvider.entries).filter(::isConfigured)
    }

    val anyConfigured: Boolean get() = route().isNotEmpty()
}

/** Plain settings live in DataStore; API keys only ever in the Keystore-backed [SecretVault]. */
class AiSettings(context: Context, private val vault: SecretVault) {
    private val store = context.applicationContext.aiDataStore

    val config: Flow<AiConfig> = store.data.map { p ->
        AiConfig(
            provider = p[PROVIDER]?.let { name -> AiProvider.entries.firstOrNull { it.name == name } },
            ollamaUrl = p[OLLAMA_URL].orEmpty(),
            models = AiProvider.entries.mapNotNull { a -> p[modelKey(a)]?.let { a to it } }.toMap(),
            withKey = AiProvider.entries.filter { p[hasKey(it)] == "1" }.toSet(),
            mode = p[MODE]?.let { name -> AiMode.entries.firstOrNull { it.name == name } } ?: legacyMode(p),
            shareDay = p[SHARE_DAY]
        )
    }

    /**
     * Before AI modes existed, a saved cloud key meant cloud AI was on (the key was entered under the
     * cloud disclosure), so such installs keep working as Connected. Everyone else starts Offline.
     */
    private fun legacyMode(p: Preferences): AiMode =
        if (AiProvider.entries.any { it.needsKey && p[hasKey(it)] == "1" }) AiMode.CONNECTED else AiMode.OFFLINE

    suspend fun current(): AiConfig = config.first()

    suspend fun setMode(mode: AiMode) {
        store.edit { it[MODE] = mode.name }
    }

    suspend fun setShareDay(share: Boolean) {
        store.edit { it[SHARE_DAY] = share }
    }

    suspend fun setProvider(provider: AiProvider?) {
        store.edit { if (provider == null) it.remove(PROVIDER) else it[PROVIDER] = provider.name }
    }

    suspend fun setOllamaUrl(url: String) {
        store.edit { it[OLLAMA_URL] = url.trim().trimEnd('/') }
    }

    suspend fun setModel(provider: AiProvider, model: String) {
        store.edit { it[modelKey(provider)] = model.trim() }
    }

    /** Blank removes the key. */
    suspend fun setKey(provider: AiProvider, key: String) {
        val clean = key.trim()
        if (clean.isEmpty()) vault.remove(secretName(provider)) else vault.put(secretName(provider), clean)
        store.edit {
            // Pin the mode first, so saving a key on a new install never turns cloud AI on without consent.
            if (it[MODE] == null) it[MODE] = legacyMode(it).name
            it[hasKey(provider)] = if (clean.isEmpty()) "0" else "1"
        }
    }

    suspend fun key(provider: AiProvider): String? = vault.get(secretName(provider))

    private fun secretName(p: AiProvider) = "ai_key_${p.name.lowercase()}"

    private companion object {
        val MODE = stringPreferencesKey("mode")
        val PROVIDER = stringPreferencesKey("provider")
        val SHARE_DAY = booleanPreferencesKey("share_day_with_cloud")
        val OLLAMA_URL = stringPreferencesKey("ollama_url")
        fun modelKey(p: AiProvider) = stringPreferencesKey("model_${p.name.lowercase()}")
        fun hasKey(p: AiProvider) = stringPreferencesKey("has_key_${p.name.lowercase()}")
    }
}

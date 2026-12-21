package com.yearzero.app.core.network

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yearzero.app.core.security.SecretVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aiDataStore: DataStore<Preferences> by preferencesDataStore(name = "ai")

/** In the canonical Auto order (Architecture.md 1.3). */
enum class AiProvider(val label: String, val defaultModel: String, val needsKey: Boolean) {
    OLLAMA("Ollama (your PC)", "qwen2.5:7b", false),
    GEMINI("Gemini", "gemini-flash-lite-latest", true),
    OPENROUTER("OpenRouter", "meta-llama/llama-3.3-70b-instruct:free", true),
    GROQ("Groq", "llama-3.3-70b-versatile", true),
    SARVAM("Sarvam", "sarvam-105b", true)
}

data class AiConfig(
    /** Null = Auto: try each configured provider in order. */
    val provider: AiProvider? = null,
    /** e.g. http://192.168.1.5:11434; blank = not used. */
    val ollamaUrl: String = "",
    val models: Map<AiProvider, String> = emptyMap(),
    val withKey: Set<AiProvider> = emptySet()
) {
    fun modelFor(p: AiProvider): String = models[p]?.takeIf { it.isNotBlank() } ?: p.defaultModel

    fun isConfigured(p: AiProvider): Boolean = if (p.needsKey) p in withKey else ollamaUrl.isNotBlank()

    /** The providers to try, in order. */
    fun route(): List<AiProvider> = (provider?.let(::listOf) ?: AiProvider.entries).filter(::isConfigured)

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
            withKey = AiProvider.entries.filter { p[hasKey(it)] == "1" }.toSet()
        )
    }

    suspend fun current(): AiConfig = config.first()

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
        store.edit { it[hasKey(provider)] = if (clean.isEmpty()) "0" else "1" }
    }

    suspend fun key(provider: AiProvider): String? = vault.get(secretName(provider))

    private fun secretName(p: AiProvider) = "ai_key_${p.name.lowercase()}"

    private companion object {
        val PROVIDER = stringPreferencesKey("provider")
        val OLLAMA_URL = stringPreferencesKey("ollama_url")
        fun modelKey(p: AiProvider) = stringPreferencesKey("model_${p.name.lowercase()}")
        fun hasKey(p: AiProvider) = stringPreferencesKey("has_key_${p.name.lowercase()}")
    }
}

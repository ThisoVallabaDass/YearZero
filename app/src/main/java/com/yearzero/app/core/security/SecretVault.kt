package com.yearzero.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.first

private val Context.secretDataStore: DataStore<Preferences> by preferencesDataStore(name = "secret_vault")

/**
 * Stores small secrets (AI API keys, lock PIN verifier) encrypted with a non-exportable
 * AES-256-GCM key in the Android Keystore. Replaces the deprecated EncryptedSharedPreferences.
 *
 * Each value is bound to its name through GCM associated data, so a ciphertext copied under
 * another name will not decrypt. If the Keystore key is lost, values read back as null.
 */
class SecretVault(context: Context) {
    private val store = context.applicationContext.secretDataStore

    suspend fun put(name: String, value: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(name.toByteArray(Charsets.UTF_8))
        val sealed = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val encoded = FORMAT_V1 + ":" + b64(cipher.iv) + ":" + b64(sealed)
        store.edit { it[stringPreferencesKey(name)] = encoded }
    }

    suspend fun get(name: String): String? {
        val encoded = store.data.first()[stringPreferencesKey(name)] ?: return null
        return runCatching {
            val parts = encoded.split(':')
            require(parts.size == 3 && parts[0] == FORMAT_V1) { "Unknown secret format" }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, unb64(parts[1])))
            cipher.updateAAD(name.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(unb64(parts[2])), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun contains(name: String): Boolean = store.data.first().contains(stringPreferencesKey(name))

    suspend fun remove(name: String) {
        store.edit { it.remove(stringPreferencesKey(name)) }
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "yearzero_secret_vault_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val FORMAT_V1 = "v1"
    }
}

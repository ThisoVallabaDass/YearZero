package com.yearzero.app.feature.finance.lock

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import com.yearzero.app.core.security.SecretVault
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

enum class LockState { LOADING, OFF, LOCKED, OPEN }

/** Turns a PIN into something that can be checked but not read back. */
object PinHash {
    fun isValid(pin: String): Boolean = pin.length in 4..12 && pin.all { it in '0'..'9' }

    fun create(pin: String): String {
        require(isValid(pin)) { "Use 4 to 12 digits." }
        val salt = ByteArray(32).also(SecureRandom()::nextBytes)
        return encode(salt) + ":" + encode(derive(pin, salt))
    }

    fun matches(pin: String, stored: String): Boolean {
        val (salt, hash) = stored.split(':').takeIf { it.size == 2 }?.map { Base64.getDecoder().decode(it) } ?: return false
        return MessageDigest.isEqual(hash, derive(pin, salt))
    }

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 150_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

/** The optional PIN in front of the Vault tab. It locks again whenever YearZero is left. */
class VaultLock(private val secrets: SecretVault) {
    private val _state = MutableStateFlow(LockState.LOADING)
    val state: StateFlow<LockState> = _state.asStateFlow()

    /** Set just before a file picker opens, because that also counts as leaving the app. */
    private var pickerOpen = false
    private var leftAt: Long? = null

    suspend fun load() {
        if (_state.value != LockState.LOADING) return
        _state.compareAndSet(LockState.LOADING, if (secrets.contains(PIN)) LockState.LOCKED else LockState.OFF)
    }

    suspend fun setPin(pin: String) {
        secrets.put(PIN, withContext(Dispatchers.Default) { PinHash.create(pin) })
        _state.value = LockState.OPEN
    }

    private suspend fun matches(pin: String): Boolean {
        val stored = secrets.get(PIN) ?: return false
        return withContext(Dispatchers.Default) { PinHash.matches(pin, stored) }
    }

    suspend fun unlock(pin: String): Boolean = matches(pin).also { if (it) _state.value = LockState.OPEN }

    fun unlockedByBiometrics() {
        _state.value = LockState.OPEN
    }

    /** Only reachable from inside the open Vault; a fingerprint also covers a forgotten PIN. */
    suspend fun remove() {
        secrets.remove(PIN)
        _state.value = LockState.OFF
    }

    suspend fun removeWithPin(pin: String): Boolean = matches(pin).also { if (it) remove() }

    fun expectReturn() {
        pickerOpen = true
    }

    fun onLeave() {
        if (pickerOpen) {
            pickerOpen = false
            leftAt = SystemClock.elapsedRealtime()
        } else lock()
    }

    fun onReturn() {
        if (leftAt?.let { SystemClock.elapsedRealtime() - it > PICKER_LIMIT } == true) lock()
        leftAt = null
    }

    private fun lock() {
        _state.compareAndSet(LockState.OPEN, LockState.LOCKED)
    }

    private companion object {
        const val PIN = "vault_pin"
        const val PICKER_LIMIT = 5 * 60_000L
    }
}

/** Android's own fingerprint prompt. Offered from Android 11, where its strength can be checked. */
object VaultBiometrics {
    fun available(context: Context): Boolean = Build.VERSION.SDK_INT >= 30 &&
        context.getSystemService(BiometricManager::class.java)
            ?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    fun ask(context: Context, title: String, onSuccess: () -> Unit) {
        if (!available(context) || Build.VERSION.SDK_INT < 30) return
        BiometricPrompt.Builder(context)
            .setTitle(title)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButton("Use PIN", context.mainExecutor) { _, _ -> }
            .build()
            .authenticate(CancellationSignal(), context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            })
    }
}

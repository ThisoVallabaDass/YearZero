package com.yearzero.app.feature.finance.backup

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Passphrase-protected local export; plaintext is never written to external storage. */
object BackupCodec {
    private val magic = byteArrayOf('M'.code.toByte(), 'O'.code.toByte(), 'S'.code.toByte(), 'B'.code.toByte(), 1)

    fun encrypt(plaintext: ByteArray, passphrase: String): ByteArray {
        require(passphrase.length >= 12) { "Use a passphrase of at least 12 characters." }
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plaintext)
        return ByteBuffer.allocate(magic.size + salt.size + iv.size + encrypted.size)
            .put(magic).put(salt).put(iv).put(encrypted).array()
    }

    fun decrypt(blob: ByteArray, passphrase: String): ByteArray {
        require(blob.size >= magic.size + 16 + 12 + 16 && blob.take(magic.size) == magic.toList()) {
            "This is not a Vault or Money OS backup."
        }
        val buffer = ByteBuffer.wrap(blob)
        buffer.position(magic.size)
        val salt = ByteArray(16).also(buffer::get)
        val iv = ByteArray(12).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
            }.doFinal(encrypted)
        } catch (_: javax.crypto.AEADBadTagException) {
            throw IllegalArgumentException("Wrong passphrase or damaged backup.")
        }
    }

    private fun key(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 210_000, 256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") }
        finally { spec.clearPassword() }
    }
}

package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private val Context.vaultDataStore by preferencesDataStore(name = "carepulse_e2ee_vault")

/**
 * Provides genuine client-side End-to-End Encryption (AES-256-GCM) for all medical records.
 * Sensitive medical payloads are encrypted before leaving the device and decrypted locally.
 * Local keys are sealed with the Android Keystore; multi-device sync uses PBKDF2-HMAC-SHA256
 * key wrapping with a user-chosen 6-digit Sync PIN or generated Recovery Code.
 */
class E2eeCryptoManager(private val context: Context) {

    private val secureRandom = SecureRandom()

    fun generateRandomMasterKey(): ByteArray {
        val key = ByteArray(32) // 256-bit AES key
        secureRandom.nextBytes(key)
        return key
    }

    fun generateSalt(): ByteArray {
        val salt = ByteArray(16)
        secureRandom.nextBytes(salt)
        return salt
    }

    fun generateRecoveryCode(): String {
        val digits = (10_000_000 + secureRandom.nextInt(90_000_000)).toString()
        return "CP-${digits.substring(0, 4)}-${digits.substring(4, 8)}"
    }

    fun encryptText(plainText: String, masterKey: ByteArray): String {
        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val keySpec = SecretKeySpec(masterKey, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptText(encodedPayload: String, masterKey: ByteArray): String? {
        return try {
            val combined = Base64.decode(encodedPayload, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return null
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val keySpec = SecretKeySpec(masterKey, "AES")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(cipherBytes)
            String(plainBytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun wrapMasterKeyWithSecret(masterKey: ByteArray, secret: String, salt: ByteArray): String {
        val wrappingKey = deriveKeyFromSecret(secret, salt)
        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(wrappingKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val wrapped = cipher.doFinal(masterKey)
        val combined = ByteArray(iv.size + wrapped.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(wrapped, 0, combined, iv.size, wrapped.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun unwrapMasterKeyWithSecret(wrappedBase64: String, secret: String, salt: ByteArray): ByteArray? {
        return try {
            val combined = Base64.decode(wrappedBase64, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return null
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val wrapped = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val wrappingKey = deriveKeyFromSecret(secret, salt)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(wrappingKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            val masterKey = cipher.doFinal(wrapped)
            if (masterKey.size == 32) masterKey else null
        } catch (_: Exception) {
            null
        }
    }

    private fun deriveKeyFromSecret(secret: String, salt: ByteArray): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(secret.trim().toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return factory.generateSecret(spec).encoded
    }

    suspend fun saveLocalMasterKey(uid: String, masterKey: ByteArray, recoveryCode: String?) {
        val sealedKey = sealWithAndroidKeystore(uid, masterKey)
        val sealedRecovery = recoveryCode?.let {
            sealWithAndroidKeystore(uid, it.toByteArray(StandardCharsets.UTF_8))
        }
        context.vaultDataStore.edit { prefs ->
            prefs[stringPreferencesKey("sealed_key_$uid")] = sealedKey
            if (sealedRecovery != null) {
                prefs[stringPreferencesKey("sealed_recovery_$uid")] = sealedRecovery
            }
        }
    }

    suspend fun loadLocalMasterKey(uid: String): ByteArray? {
        val prefs = context.vaultDataStore.data.first()
        val sealed = prefs[stringPreferencesKey("sealed_key_$uid")] ?: return null
        val unsealed = unsealWithAndroidKeystore(uid, sealed) ?: return null
        return if (unsealed.size == 32) unsealed else null
    }

    suspend fun loadLocalRecoveryCode(uid: String): String? {
        val prefs = context.vaultDataStore.data.first()
        val sealed = prefs[stringPreferencesKey("sealed_recovery_$uid")] ?: return null
        val bytes = unsealWithAndroidKeystore(uid, sealed) ?: return null
        return String(bytes, StandardCharsets.UTF_8)
    }

    suspend fun clearLocalRecoveryCode(uid: String) {
        context.vaultDataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey("sealed_recovery_$uid"))
        }
    }

    private fun getOrCreateKeystoreSecretKey(uid: String): SecretKey {
        val alias = "carepulse_seal_${uid.take(32)}"
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun sealWithAndroidKeystore(uid: String, rawBytes: ByteArray): String {
        val secretKey = getOrCreateKeystoreSecretKey(uid)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(rawBytes)
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun unsealWithAndroidKeystore(uid: String, encoded: String): ByteArray? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return null
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val encrypted = combined.copyOfRange(1 + ivLen, combined.size)
            val secretKey = getOrCreateKeystoreSecretKey(uid)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(encrypted)
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH = 12
        const val GCM_TAG_BITS = 128
        const val PBKDF2_ITERATIONS = 100_000
    }
}

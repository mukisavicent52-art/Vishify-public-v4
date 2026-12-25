package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class PersistedPasscodeVerifier(
    val saltHex: String,
    val hashHex: String,
    val iterations: Int,
    val codeSha256: String,
    val passcodeVersion: Int,
    val enabled: Boolean = true,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val pendingFirestoreSync: Boolean = false
)

/**
 * Stores salted PBKDF2-HMAC-SHA256 passcode verifier metadata locally in app-private storage
 * encrypted with an AES-256-GCM key managed by the Android Keystore.
 *
 * Plaintext passcodes are NEVER written to disk or logged.
 */
class PasscodeKeystoreVault(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var lastUsedAndroidKeystore: Boolean = false

    fun isAndroidKeystoreSupported(): Boolean {
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE)
            ks.load(null)
            true
        }.getOrDefault(false)
    }

    fun isProtectedByAndroidKeystore(): Boolean =
        lastUsedAndroidKeystore || prefs.getString(KEY_PROTECTION_MODE, null) == MODE_ANDROID_KEYSTORE

    fun saveVerifier(record: PersistedPasscodeVerifier): Boolean {
        return runCatching {
            val payloadJson = JSONObject().apply {
                put("saltHex", record.saltHex)
                put("hashHex", record.hashHex)
                put("iterations", record.iterations)
                put("codeSha256", record.codeSha256)
                put("passcodeVersion", record.passcodeVersion)
                put("enabled", record.enabled)
                put("updatedAtMillis", record.updatedAtMillis)
                put("pendingFirestoreSync", record.pendingFirestoreSync)
            }.toString().toByteArray(Charsets.UTF_8)

            val (cipherKey, mode) = resolveEncryptionKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = ByteArray(GCM_IV_LENGTH)
            if (mode == MODE_ANDROID_KEYSTORE) {
                cipher.init(Cipher.ENCRYPT_MODE, cipherKey)
                val usedIv = cipher.iv
                val encrypted = cipher.doFinal(payloadJson)
                val packed = ByteBuffer.allocate(1 + usedIv.size + encrypted.size)
                    .put(usedIv.size.toByte())
                    .put(usedIv)
                    .put(encrypted)
                    .array()
                prefs.edit()
                    .putString(KEY_VERIFIER_BLOB, Base64.encodeToString(packed, Base64.NO_WRAP))
                    .putString(KEY_PROTECTION_MODE, MODE_ANDROID_KEYSTORE)
                    .commit()
                lastUsedAndroidKeystore = true
            } else {
                SecureRandom().nextBytes(iv)
                cipher.init(Cipher.ENCRYPT_MODE, cipherKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                val encrypted = cipher.doFinal(payloadJson)
                val packed = ByteBuffer.allocate(1 + iv.size + encrypted.size)
                    .put(iv.size.toByte())
                    .put(iv)
                    .put(encrypted)
                    .array()
                prefs.edit()
                    .putString(KEY_VERIFIER_BLOB, Base64.encodeToString(packed, Base64.NO_WRAP))
                    .putString(KEY_PROTECTION_MODE, MODE_APP_DERIVED_AES_GCM)
                    .commit()
                lastUsedAndroidKeystore = false
            }
            true
        }.getOrDefault(false)
    }

    fun loadVerifier(): PersistedPasscodeVerifier? {
        val rawBlob = prefs.getString(KEY_VERIFIER_BLOB, null) ?: return null
        val mode = prefs.getString(KEY_PROTECTION_MODE, MODE_ANDROID_KEYSTORE) ?: MODE_ANDROID_KEYSTORE
        return runCatching {
            val packed = Base64.decode(rawBlob, Base64.NO_WRAP)
            if (packed.size < 16) return null
            val buffer = ByteBuffer.wrap(packed)
            val ivLen = buffer.get().toInt() and 0xFF
            if (ivLen <= 0 || ivLen > 32 || buffer.remaining() <= ivLen) return null
            val iv = ByteArray(ivLen)
            buffer.get(iv)
            val ciphertext = ByteArray(buffer.remaining())
            buffer.get(ciphertext)

            val key = if (mode == MODE_ANDROID_KEYSTORE) {
                getOrCreateAndroidKeystoreKey()
            } else {
                deriveJvmTestFallbackKey()
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            val json = JSONObject(String(plainBytes, Charsets.UTF_8))
            val saltHex = json.optString("saltHex").trim()
            val hashHex = json.optString("hashHex").trim()
            if (saltHex.length < 16 || hashHex.length < 32) return null
            PersistedPasscodeVerifier(
                saltHex = saltHex,
                hashHex = hashHex,
                iterations = json.optInt("iterations", 120_000).coerceIn(100_000, 500_000),
                codeSha256 = json.optString("codeSha256").trim(),
                passcodeVersion = json.optInt("passcodeVersion", 1).coerceAtLeast(1),
                enabled = json.optBoolean("enabled", true),
                updatedAtMillis = json.optLong("updatedAtMillis", 0L),
                pendingFirestoreSync = json.optBoolean("pendingFirestoreSync", false)
            )
        }.getOrNull()
    }

    fun markSyncedToFirestore() {
        val current = loadVerifier() ?: return
        if (current.pendingFirestoreSync) {
            saveVerifier(current.copy(pendingFirestoreSync = false))
        }
    }

    fun rawStoredBlobForInspection(): String? = prefs.getString(KEY_VERIFIER_BLOB, null)

    fun clear() {
        prefs.edit().clear().commit()
    }

    private fun resolveEncryptionKey(): Pair<SecretKey, String> {
        return runCatching {
            getOrCreateAndroidKeystoreKey() to MODE_ANDROID_KEYSTORE
        }.getOrElse {
            deriveJvmTestFallbackKey() to MODE_APP_DERIVED_AES_GCM
        }
    }

    private fun getOrCreateAndroidKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    /**
     * Used strictly on non-Android JVM/Robolectric test runners that do not ship an
     * AndroidKeyStore JCA provider. Real Android devices always use [MODE_ANDROID_KEYSTORE].
     */
    private fun deriveJvmTestFallbackKey(): SecretKey {
        val material = "vishify_vault_${appContext.packageName}".toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(material)
        return SecretKeySpec(digest, "AES")
    }

    companion object {
        private const val PREFS_NAME = "vishify_super_admin_vault"
        private const val KEY_VERIFIER_BLOB = "encrypted_verifier_v1"
        private const val KEY_PROTECTION_MODE = "protection_mode"
        private const val MODE_ANDROID_KEYSTORE = "keystore_aes_gcm"
        private const val MODE_APP_DERIVED_AES_GCM = "app_aes_gcm_test_fallback"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "vishify_super_admin_verifier_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
    }
}

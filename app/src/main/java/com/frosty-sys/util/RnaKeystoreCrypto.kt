package com.frostysys.util

import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Zero-dependency direct AndroidKeyStore AES-256-GCM encryption utility (API 23–36).
 *
 * - Never uses deprecated Jetpack `EncryptedSharedPreferences` / `security-crypto`.
 * - Uses StrongBox Keymaster when available (API 28+), automatically falling back to TEE.
 * - Uses a fresh 12-byte random IV per encryption with format `v1:<b64iv>:<b64ct>`.
 * - Transparently migrates legacy plaintext SharedPreferences values on first read.
 * - Crash-safe: handles Keystore invalidation/unavailability gracefully without crashing TV UI.
 */
object RnaKeystoreCrypto {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "rna_tv_aes256_gcm_master_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    const val VERSION_PREFIX = "v1:"

    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedSecretKey: SecretKey? = null

    private fun getOrCreateKey(context: Context? = null): SecretKey? {
        cachedSecretKey?.let { return it }
        synchronized(this) {
            cachedSecretKey?.let { return it }
            return try {
                val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                if (ks.containsAlias(KEY_ALIAS)) {
                    val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
                    if (existing != null) {
                        cachedSecretKey = existing
                        return existing
                    }
                }
                val hasStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    context?.packageManager?.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE) == true
                val generated = tryGenerateKey(useStrongBox = hasStrongBox)
                    ?: if (hasStrongBox) tryGenerateKey(useStrongBox = false) else null
                cachedSecretKey = generated
                generated
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun tryGenerateKey(useStrongBox: Boolean): SecretKey? {
        return try {
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val builder = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && useStrongBox) {
                builder.setIsStrongBoxBacked(true)
            }
            kg.init(builder.build())
            kg.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Encrypts [plaintext] into `v1:<b64iv>:<b64ct>` using AES-256-GCM.
     * Returns empty string for empty input. Falls back safely if Keystore is unavailable.
     */
    fun encrypt(plaintext: String, context: Context? = null): String {
        if (plaintext.isEmpty()) return ""
        if (plaintext.startsWith(VERSION_PREFIX)) return plaintext
        val key = getOrCreateKey(context) ?: return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv ?: ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
            "$VERSION_PREFIX$ivB64:$ctB64"
        } catch (_: Exception) {
            // In case the key was permanently invalidated, try recreating once
            runCatching {
                cachedSecretKey = null
                val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
            }
            val retryKey = getOrCreateKey(context) ?: return ""
            try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, retryKey)
                val iv = cipher.iv ?: return ""
                val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
                val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
                val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
                "$VERSION_PREFIX$ivB64:$ctB64"
            } catch (_: Exception) {
                ""
            }
        }
    }

    /**
     * Decrypts a `v1:<b64iv>:<b64ct>` ciphertext using AES-256-GCM.
     * Returns empty string on tampering, corruption, or Keystore failure.
     */
    fun decrypt(encoded: String, context: Context? = null): String {
        if (encoded.isEmpty()) return ""
        if (!encoded.startsWith(VERSION_PREFIX)) return encoded
        val body = encoded.removePrefix(VERSION_PREFIX)
        val sep = body.indexOf(':')
        if (sep <= 0 || sep >= body.lastIndex) return ""
        val key = getOrCreateKey(context) ?: return ""
        return try {
            val iv = Base64.decode(body.substring(0, sep), Base64.NO_WRAP)
            val ct = Base64.decode(body.substring(sep + 1), Base64.NO_WRAP)
            if (iv.size != GCM_IV_BYTES || ct.isEmpty()) return ""
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Reads a secret string from [prefs]. If a non-empty legacy plaintext value is found
     * (does not start with `v1:`), it transparently encrypts and re-saves it in place.
     */
    fun getDecryptedOrMigrate(
        context: Context,
        prefs: SharedPreferences,
        prefKey: String
    ): String {
        val raw = prefs.getString(prefKey, "")?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return if (raw.startsWith(VERSION_PREFIX)) {
            decrypt(raw, context).trim()
        } else {
            val encrypted = encrypt(raw, context)
            if (encrypted.startsWith(VERSION_PREFIX)) {
                prefs.edit().putString(prefKey, encrypted).apply()
            }
            raw
        }
    }

    /**
     * Stores [plaintext] encrypted under [prefKey] inside [prefs] (or removes/clears when blank).
     */
    fun putEncrypted(
        context: Context,
        editor: SharedPreferences.Editor,
        prefKey: String,
        plaintext: String
    ) {
        val clean = plaintext.trim()
        if (clean.isEmpty()) {
            editor.putString(prefKey, "")
            return
        }
        val encrypted = encrypt(clean, context)
        if (encrypted.startsWith(VERSION_PREFIX)) {
            editor.putString(prefKey, encrypted)
        } else {
            // Never silently write unencrypted sensitive material if Keystore fails hard
            editor.putString(prefKey, "")
        }
    }

    /**
     * SHA-256 hex digest helper for storing bearer token hashes & constant-time checks.
     */
    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Constant-time string equality check to mitigate timing attacks on tokens and PINs.
     */
    fun constantTimeEquals(a: String, b: String): Boolean {
        val ab = a.toByteArray(Charsets.UTF_8)
        val bb = b.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(ab, bb)
    }

    /**
     * Generates a 256-bit cryptographically random URL-safe bearer token.
     */
    fun generateBearerToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    /**
     * Encrypts a UTF-8 JSON payload for Native Mobile App <-> TV LAN traffic using a
     * shared 256-bit key derived via SHA-256(token) with AES-256-GCM + fresh 12-byte IV.
     */
    fun encryptLanPayload(token: String, plaintext: String): String? {
        if (token.isBlank() || plaintext.isEmpty()) return null
        return try {
            val keyBytes = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
            val secret = javax.crypto.spec.SecretKeySpec(keyBytes, "AES")
            val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(GCM_TAG_BITS, iv))
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            "ENC1:" + Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decrypts a `ENC1:<b64iv>:<b64ct>` payload received over LAN using SHA-256(token).
     */
    fun decryptLanPayload(token: String, frame: String): String? {
        if (token.isBlank() || !frame.startsWith("ENC1:")) return null
        val body = frame.removePrefix("ENC1:")
        val sep = body.indexOf(':')
        if (sep <= 0 || sep >= body.lastIndex) return null
        return try {
            val keyBytes = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
            val secret = javax.crypto.spec.SecretKeySpec(keyBytes, "AES")
            val iv = Base64.decode(body.substring(0, sep), Base64.NO_WRAP)
            val ct = Base64.decode(body.substring(sep + 1), Base64.NO_WRAP)
            if (iv.size != GCM_IV_BYTES || ct.isEmpty()) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}

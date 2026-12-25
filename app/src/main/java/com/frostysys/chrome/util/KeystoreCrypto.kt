package com.frostysys.chrome.util

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object KeystoreCrypto {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "chrome_steroids_aes256_gcm_v1"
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

    fun encrypt(plaintext: String, context: Context? = null): String {
        if (plaintext.isEmpty()) return ""
        if (plaintext.startsWith(VERSION_PREFIX)) return plaintext
        val key = getOrCreateKey(context) ?: return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv ?: ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            "$VERSION_PREFIX${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(ct, Base64.NO_WRAP)}"
        } catch (_: Exception) {
            ""
        }
    }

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

    fun getDecryptedOrMigrate(context: Context, prefs: SharedPreferences, prefKey: String): String {
        val raw = prefs.getString(prefKey, "")?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return if (raw.startsWith(VERSION_PREFIX)) {
            decrypt(raw, context).trim()
        } else {
            val enc = encrypt(raw, context)
            if (enc.startsWith(VERSION_PREFIX)) prefs.edit().putString(prefKey, enc).apply()
            raw
        }
    }

    fun putEncrypted(context: Context, editor: SharedPreferences.Editor, prefKey: String, plaintext: String) {
        val clean = plaintext.trim()
        if (clean.isEmpty()) {
            editor.putString(prefKey, "")
            return
        }
        val enc = encrypt(clean, context)
        editor.putString(prefKey, if (enc.startsWith(VERSION_PREFIX)) enc else "")
    }
}

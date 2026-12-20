package io.github.mihsian77.mirrorhub

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * GitHub token 本地存储：Android Keystore 里生成不可导出的 AES 密钥，
 * SharedPreferences 只放密文和 IV，明文不落盘。
 *
 * 旧版本把 token 明文放在 mirrorhub 偏好文件里，首次读取时自动搬过来并删掉旧字段。
 */
object TokenStore {
    private const val SECRET_PREFS = "mirrorhub_token"
    private const val KEY_TOKEN = "token"
    private const val LEGACY_PREFS = "mirrorhub"
    private const val LEGACY_KEY = "github_token"
    private const val PREFIX = "enc:"
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "mirrorhub_github_token"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    @Synchronized
    fun read(context: Context): String? {
        val prefs = context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_TOKEN, null)
        if (!stored.isNullOrBlank() && stored.startsWith(PREFIX)) {
            val token = decrypt(stored.removePrefix(PREFIX))
            if (!token.isNullOrBlank()) return token
            // 密钥丢了或密文坏了，删掉避免每次启动都解一次
            prefs.edit().remove(KEY_TOKEN).apply()
        }

        val legacy = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
            .getString(LEGACY_KEY, null)?.trim()
        if (!legacy.isNullOrBlank()) {
            if (save(context, legacy)) {
                context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
                    .edit().remove(LEGACY_KEY).apply()
                return legacy
            }
        }
        return null
    }

    /** 存成功返回 true；系统密钥库不可用时返回 false，不退回明文存储。 */
    @Synchronized
    fun save(context: Context, token: String): Boolean {
        val clean = token.trim()
        if (clean.isEmpty()) {
            clear(context)
            return true
        }
        val encrypted = encrypt(clean) ?: return false
        context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TOKEN, PREFIX + encrypted).apply()
        context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
            .edit().remove(LEGACY_KEY).apply()
        return true
    }

    @Synchronized
    fun clear(context: Context) {
        context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_TOKEN).apply()
        context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
            .edit().remove(LEGACY_KEY).apply()
    }

    private fun encrypt(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + "." +
            Base64.encodeToString(body, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(payload: String): String? = runCatching {
        val parts = payload.split('.', limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val body = Base64.decode(parts[1], Base64.NO_WRAP)
        val key = existingKey() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(body), Charsets.UTF_8)
    }.getOrNull()

    private fun existingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        return keyStore.getKey(ALIAS, null) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey {
        existingKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
package com.mirrorhub.android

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
    private const val KEY_REFRESH = "refresh_token"
    private const val KEY_ACCESS_EXPIRES = "access_expires_at"
    private const val KEY_REFRESH_EXPIRES = "refresh_expires_at"
    private const val KEY_PENDING_OAUTH = "oauth_pending"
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
            clearOAuthFields(prefs)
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

    /** 存手动 token 或旧的单 token；会清掉 OAuth refresh token 与过期时间。 */
    @Synchronized
    fun save(context: Context, token: String): Boolean {
        val clean = token.trim()
        if (clean.isEmpty()) {
            clear(context)
            return true
        }
        val encrypted = encrypt(clean) ?: return false
        context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TOKEN, PREFIX + encrypted)
            .remove(KEY_REFRESH)
            .remove(KEY_ACCESS_EXPIRES)
            .remove(KEY_REFRESH_EXPIRES)
            .apply()
        context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
            .edit().remove(LEGACY_KEY).apply()
        return true
    }

    /** 保存 OAuth access token 与可选的 refresh token/过期时间；全部凭据加密后才写入。 */
    @Synchronized
    fun saveOAuth(
        context: Context,
        accessToken: String,
        refreshToken: String?,
        expiresInSeconds: Long?,
        refreshExpiresInSeconds: Long?,
    ): Boolean {
        val access = accessToken.trim()
        if (access.isEmpty()) return false
        val encryptedAccess = encrypt(access) ?: return false
        val encryptedRefresh = refreshToken?.trim()?.takeIf { it.isNotEmpty() }?.let { encrypt(it) }
        if (!refreshToken.isNullOrBlank() && encryptedRefresh == null) return false
        val now = System.currentTimeMillis()
        val accessExpires = expiresInSeconds?.takeIf { it > 0 }?.let { now + it * 1000L } ?: 0L
        val refreshExpires = refreshExpiresInSeconds?.takeIf { it > 0 }?.let { now + it * 1000L } ?: 0L
        val editor = context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TOKEN, PREFIX + encryptedAccess)
            .putLong(KEY_ACCESS_EXPIRES, accessExpires)
            .putLong(KEY_REFRESH_EXPIRES, refreshExpires)
        if (encryptedRefresh != null) editor.putString(KEY_REFRESH, PREFIX + encryptedRefresh)
        else editor.remove(KEY_REFRESH)
        editor.apply()
        context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
            .edit().remove(LEGACY_KEY).apply()
        return true
    }

    fun refreshToken(context: Context): String? {
        val prefs = context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_REFRESH, null) ?: return null
        if (!stored.startsWith(PREFIX)) return null
        val token = decrypt(stored.removePrefix(PREFIX))
        if (token.isNullOrBlank()) {
            prefs.edit().remove(KEY_REFRESH).apply()
            return null
        }
        return token
    }

    fun accessExpiresAt(context: Context): Long =
        context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE).getLong(KEY_ACCESS_EXPIRES, 0L)

    fun refreshExpiresAt(context: Context): Long =
        context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE).getLong(KEY_REFRESH_EXPIRES, 0L)

    @Synchronized
    fun savePendingOAuth(context: Context, pending: GitHubOAuth.PendingLogin): Boolean {
        val payload = "${pending.state}\n${pending.verifier}\n${pending.createdAt}"
        val encrypted = encrypt(payload) ?: return false
        context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_PENDING_OAUTH, PREFIX + encrypted).apply()
        return true
    }

    fun readPendingOAuth(context: Context): GitHubOAuth.PendingLogin? {
        val prefs = context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_PENDING_OAUTH, null) ?: return null
        if (!stored.startsWith(PREFIX)) return null
        val plain = decrypt(stored.removePrefix(PREFIX)) ?: run {
            prefs.edit().remove(KEY_PENDING_OAUTH).apply()
            return null
        }
        val parts = plain.split('\n', limit = 3)
        if (parts.size != 3) {
            prefs.edit().remove(KEY_PENDING_OAUTH).apply()
            return null
        }
        val createdAt = parts[2].toLongOrNull()
        if (createdAt == null || parts[0].isBlank() || parts[1].isBlank()) {
            prefs.edit().remove(KEY_PENDING_OAUTH).apply()
            return null
        }
        return GitHubOAuth.PendingLogin(parts[0], parts[1], createdAt)
    }

    @Synchronized
    fun clearPendingOAuth(context: Context) {
        context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_PENDING_OAUTH).apply()
    }

    @Synchronized
    fun clear(context: Context) {
        clearOAuthFields(context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE))
        context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_PENDING_OAUTH).apply()
        context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
            .edit().remove(LEGACY_KEY).apply()
    }

    private fun clearOAuthFields(prefs: android.content.SharedPreferences) {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_REFRESH)
            .remove(KEY_ACCESS_EXPIRES)
            .remove(KEY_REFRESH_EXPIRES)
            .apply()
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
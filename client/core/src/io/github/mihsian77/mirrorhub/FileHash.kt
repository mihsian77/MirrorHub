package io.github.mihsian77.mirrorhub

import java.io.File
import java.security.MessageDigest

/** 文件摘要与 GitHub Release `digest` 字段归一化。 */
object FileHash {

    private val HEX_64 = Regex("^[0-9a-f]{64}$")

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /**
     * GitHub 资产摘要格式是 `sha256:<64位十六进制>`，也接受裸摘要。
     * 其他算法、长度不对或空值都返回 null，表示没有可用对照值。
     */
    fun normalizeSha256(raw: String?): String? {
        val value = raw?.trim()?.lowercase() ?: return null
        val hex = when {
            value.startsWith("sha256:") -> value.removePrefix("sha256:")
            else -> value
        }.trim()
        return hex.takeIf { HEX_64.matches(it) }
    }
}
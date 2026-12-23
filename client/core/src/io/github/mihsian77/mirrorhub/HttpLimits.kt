package io.github.mihsian77.mirrorhub

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** 读取网络响应体时的统一上限，避免第三方镜像/翻译接口返回超大内容把内存吃光。 */
internal object HttpLimits {
    const val MAX_API_BYTES = 8 * 1024 * 1024
    const val MAX_TRANSLATION_BYTES = 1 * 1024 * 1024
    private const val CHUNK = 16 * 1024

    class TooLargeException(limit: Int) : IOException("response_too_large($limit)")

    fun readText(input: InputStream, limit: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(CHUNK)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (n == 0) continue
            total += n
            if (total > limit) throw TooLargeException(limit)
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
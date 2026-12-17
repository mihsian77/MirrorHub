package io.github.mihsian77.mirrorhub

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class DownloadResult(
    val ok: Boolean,
    val file: File,
    val bytes: Long,
    val nodeId: String?,
    val error: String?,
    val cancelled: Boolean = false,
    /** 试过的节点数，报错时告诉用户换了几家还是不行 */
    val nodesTried: Int = 0,
    /** 每个失败节点的原始错误（节点id: 原因），报错时汇总用 */
    val errors: List<String> = emptyList(),
)

/**
 * 顺序换节点下载：一个节点失败就换下一个，本地已有部分时用 Range 续传。
 * 不做多线程分块——GitHub Release 的镜像节点对 Range 支持参差，分块反而更容易踩坑。
 */
object Downloader {

    private class RestartNeeded : Exception()

    private class Cancelled : Exception()

    fun download(
        target: GitHubUrl,
        candidates: List<Candidate>,
        outFile: File,
        timeoutMs: Int = 20000,
        attemptsPerNode: Int = 2,
        onProgress: ((written: Long, total: Long?) -> Unit)? = null,
        shouldCancel: (() -> Boolean)? = null,
    ): DownloadResult {
        if (candidates.isEmpty()) return DownloadResult(false, outFile, 0, null, "没有可用节点", nodesTried = 0)
        outFile.parentFile?.mkdirs()

        val errors = mutableListOf<String>()
        var tried = 0
        for (candidate in candidates) {
            tried++
            var attempts = 0
            var restarts = 0
            var nodeError: String? = null
            while (attempts < attemptsPerNode) {
                attempts++
                try {
                    val link = LinkBuilder.build(candidate.url, candidate.urlTemplate, target)
                    fetchOnce(link, outFile, timeoutMs, onProgress, shouldCancel)
                    return DownloadResult(true, outFile, outFile.length(), candidate.id, null, nodesTried = tried)
                } catch (e: Cancelled) {
                    // 取消不算失败，已下的部分留着，下次同链接还能 Range 续传
                    return DownloadResult(false, outFile, if (outFile.exists()) outFile.length() else 0, candidate.id, "已取消", true, tried)
                } catch (e: RestartNeeded) {
                    // 服务端不认本地那段（416），文件已删，同一节点重来一次
                    if (restarts++ >= 1) {
                        nodeError = "${candidate.id}: range_not_satisfiable"
                        break
                    }
                    attempts--
                } catch (e: Exception) {
                    nodeError = "${candidate.id}: ${e.javaClass.simpleName} ${e.message.orEmpty()}".trim()
                }
            }
            nodeError?.let { errors += it }
        }
        return DownloadResult(
            false, outFile, if (outFile.exists()) outFile.length() else 0, null,
            errors.lastOrNull() ?: "unknown", nodesTried = tried, errors = errors,
        )
    }

    private fun fetchOnce(
        link: String,
        out: File,
        timeoutMs: Int,
        onProgress: ((written: Long, total: Long?) -> Unit)?,
        shouldCancel: (() -> Boolean)?,
    ) {
        var conn: HttpURLConnection? = null
        try {
            val existing = if (out.exists()) out.length() else 0L
            conn = URL(link).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "MirrorHub-Android/0.1")
            if (existing > 0) conn.setRequestProperty("Range", "bytes=$existing-")

            val code = conn.responseCode
            when {
                code == 416 -> {
                    out.delete()
                    throw RestartNeeded()
                }
                code !in 200..299 -> throw IOException("HTTP $code")
            }

            val append = code == 206 && existing > 0
            if (!append) out.delete()
            var written = if (append) existing else 0L
            val length = conn.contentLengthLong
            val total = if (length > 0) (if (append) existing + length else length) else null

            conn.inputStream.use { input ->
                FileOutputStream(out, append).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (shouldCancel?.invoke() == true) throw Cancelled()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        written += n
                        onProgress?.invoke(written, total)
                    }
                }
            }
        } finally {
            conn?.disconnect()
        }
    }
}

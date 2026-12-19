package io.github.mihsian77.mirrorhub

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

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

    /** 连续这么多个节点都是 4xx，基本不是节点的问题，别把剩下的节点再跑一遍 */
    private const val CLIENT_ERROR_STOP = 5

    /** 这么久没收到任何数据就收手，失败路径别让用户干等几分钟 */
    private const val DEFAULT_STALL_BUDGET_MS = 120_000L

    fun download(
        target: GitHubUrl,
        candidates: List<Candidate>,
        outFile: File,
        timeoutMs: Int = 20000,
        attemptsPerNode: Int = 2,
        stallBudgetMs: Long = DEFAULT_STALL_BUDGET_MS,
        onProgress: ((written: Long, total: Long?) -> Unit)? = null,
        shouldCancel: (() -> Boolean)? = null,
    ): DownloadResult {
        if (candidates.isEmpty()) return DownloadResult(false, outFile, 0, null, "没有可用节点", nodesTried = 0)
        outFile.parentFile?.mkdirs()

        val errors = mutableListOf<String>()
        var tried = 0
        var clientErrorStreak = 0
        var lastProgressAt = System.currentTimeMillis()

        // 连接和读响应都是阻塞调用，只在循环里查取消标志没用；
        // 起个守护线程盯着，一取消就把当前连接断开，让阻塞中的调用立刻抛出来
        val active = AtomicReference<HttpURLConnection?>(null)
        val done = AtomicBoolean(false)
        val watcher = if (shouldCancel != null) Thread {
            while (!done.get()) {
                if (shouldCancel.invoke()) {
                    active.getAndSet(null)?.disconnect()
                    break
                }
                try {
                    Thread.sleep(100)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }.apply {
            isDaemon = true
            name = "mirrorhub-download-cancel"
            start()
        } else null

        fun cancelled(nodeId: String?) = DownloadResult(
            false, outFile, if (outFile.exists()) outFile.length() else 0, nodeId, "已取消", true, tried,
        )

        try {
            for (candidate in candidates) {
                if (shouldCancel?.invoke() == true) return cancelled(null)
                if (System.currentTimeMillis() - lastProgressAt > stallBudgetMs) break
                tried++
                var attempts = 0
                var restarts = 0
                var nodeError: String? = null
                var nodeClientError = false
                while (attempts < attemptsPerNode) {
                    if (shouldCancel?.invoke() == true) return cancelled(candidate.id)
                    attempts++
                    try {
                        val link = LinkBuilder.build(candidate.url, candidate.urlTemplate, target)
                        fetchOnce(link, outFile, timeoutMs, active) { written, total ->
                            lastProgressAt = System.currentTimeMillis()
                            onProgress?.invoke(written, total)
                        }
                        return DownloadResult(true, outFile, outFile.length(), candidate.id, null, nodesTried = tried)
                    } catch (e: RestartNeeded) {
                        // 服务端不认本地那段（416），文件已删，同一节点重来一次
                        if (restarts++ >= 1) {
                            nodeError = "${candidate.id}: range_not_satisfiable"
                            break
                        }
                        attempts--
                    } catch (e: Exception) {
                        // 被取消线程断开连接时这里会抛 IOException，先认取消
                        if (shouldCancel?.invoke() == true) return cancelled(candidate.id)
                        nodeError = "${candidate.id}: ${e.javaClass.simpleName} ${e.message.orEmpty()}".trim()
                        nodeClientError = isClientError(e)
                        if (!retrySameNode(e)) break
                    }
                }
                nodeError?.let { errors += it }
                if (nodeClientError) {
                    if (++clientErrorStreak >= CLIENT_ERROR_STOP) break
                } else {
                    clientErrorStreak = 0
                }
            }
        } finally {
            done.set(true)
            watcher?.interrupt()
            active.getAndSet(null)?.disconnect()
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
        active: AtomicReference<HttpURLConnection?>,
        onProgress: ((written: Long, total: Long?) -> Unit)?,
    ) {
        var conn: HttpURLConnection? = null
        try {
            val existing = if (out.exists()) out.length() else 0L
            conn = URL(link).openConnection() as HttpURLConnection
            active.set(conn)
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
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        written += n
                        onProgress?.invoke(written, total)
                    }
                }
            }
        } finally {
            if (conn != null) {
                active.compareAndSet(conn, null)
                conn.disconnect()
            }
        }
    }

    private fun httpCode(e: Exception): Int? {
        val msg = e.message ?: return null
        if (!msg.startsWith("HTTP ")) return null
        return msg.removePrefix("HTTP ").substringBefore(" ").toIntOrNull()
    }

    /** 4xx 里 408/429 是临时性的，其他 4xx 换几次都一样 */
    private fun isClientError(e: Exception): Boolean {
        val code = httpCode(e) ?: return false
        return code in 400..499 && code != 408 && code != 429
    }

    /** 同一节点要不要再试一次：4xx 和超时都别浪费时间，超时说明这个节点慢或不通 */
    private fun retrySameNode(e: Exception): Boolean {
        val code = httpCode(e)
        if (code != null) return code == 408 || code == 429 || code >= 500
        return e !is SocketTimeoutException
    }
}
package io.github.mihsian77.mirrorhub

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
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
    /** 每个失败节点的原始错误（节点id: 原因）；下载成功时也保留，供「下载路线」回看 */
    val errors: List<String> = emptyList(),
    /** 下载完成后对本地文件实算的 SHA-256（小写十六进制） */
    val sha256: String? = null,
    /** 取消后是否留下了可续传的 .part；分块下载取消时会清掉预分配文件，下次重新开始 */
    val resumable: Boolean = false,
)

/**
 * 换节点下载：节点之间顺序尝试，单个节点内可按 Range 多连接分块。
 * 先发一个 bytes=0-0 探测 Range 支持，支持且文件够大才分块；
 * 已有 .part 续传、服务器不支持 206、分块失败时都回退到单流逻辑。
 */
object Downloader {

    private class RestartNeeded : Exception()

    /** 连续这么多个节点都是 4xx，基本不是节点的问题，别把剩下的节点再跑一遍 */
    private const val CLIENT_ERROR_STOP = 5

    /** 这么久没收到任何数据就收手，失败路径别让用户干等几分钟 */
    private const val DEFAULT_STALL_BUDGET_MS = 120_000L

    /** 低于这个大小不值得拆连接，探针和线程开销比省下的时间多 */
    private const val MULTI_MIN_BYTES = 1_000_000L
    private const val MAX_CONNECTIONS = 8

    /** 所有镜像节点都失败后直连 GitHub 源站时使用的节点 id，下载路线里据此显示「直连 GitHub」 */
    const val DIRECT_ID = DownloadFailure.DIRECT_NODE_ID

    private data class RangeProbe(val total: Long?, val etag: String?)

    /** 当前下载里所有活动连接，取消/分片失败时统一断开 */
    private class ActiveConnections(private val shouldCancel: (() -> Boolean)?) {
        private val conns = java.util.concurrent.ConcurrentHashMap.newKeySet<HttpURLConnection>()
        private val done = AtomicBoolean(false)
        private val watcher: Thread? = if (shouldCancel != null) Thread {
            while (!done.get()) {
                if (shouldCancel.invoke()) {
                    abortAll()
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

        fun attach(conn: HttpURLConnection) {
            if (shouldCancel?.invoke() == true) throw IOException("cancelled")
            conns.add(conn)
            if (shouldCancel?.invoke() == true) throw IOException("cancelled")
        }

        fun detach(conn: HttpURLConnection) {
            conns.remove(conn)
            conn.disconnect()
        }

        fun isCancelled(): Boolean = shouldCancel?.invoke() == true

        fun abortAll() {
            conns.forEach { runCatching { it.disconnect() } }
        }

        fun close() {
            done.set(true)
            watcher?.interrupt()
            abortAll()
        }
    }

    fun download(
        target: GitHubUrl,
        candidates: List<Candidate>,
        outFile: File,
        timeoutMs: Int = 20_000,
        connectTimeoutMs: Int = minOf(8_000, timeoutMs),
        attemptsPerNode: Int = 2,
        stallBudgetMs: Long = DEFAULT_STALL_BUDGET_MS,
        /** GitHub Release 提供的资产摘要；给了就必须对上，否则删掉重下、换下一个节点 */
        expectedSha256: String? = null,
        /** 单个节点内的 Range 连接数；1 表示保持单流，节点不支持 Range 时自动回退 */
        connections: Int = 1,
        /** 所有镜像都失败后直连 GitHub 源站试一次；null 表示不直连 */
        directUrl: String? = null,
        /** .part 绑定用的来源地址；null 时退回 target.original */
        sourceUrl: String? = null,
        onProgress: ((written: Long, total: Long?) -> Unit)? = null,
        /** 开始尝试某个节点时回调，界面用来显示当前节点 */
        onNodeStart: ((nodeId: String) -> Unit)? = null,
        shouldCancel: (() -> Boolean)? = null,
    ): DownloadResult {
        val direct = directUrl?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        if (candidates.isEmpty() && direct == null) return DownloadResult(false, outFile, 0, null, "没有可用节点", nodesTried = 0)
        val expectedDigest = FileHash.normalizeSha256(expectedSha256)
        val bindingUrl = sourceUrl?.takeIf { it.isNotBlank() } ?: target.original
        outFile.parentFile?.mkdirs()
        val parallel = connections.coerceIn(1, MAX_CONNECTIONS)
        DownloadFiles.preparePart(outFile, bindingUrl, expectedDigest)
        val directCandidate = direct?.let { Candidate(DIRECT_ID, it) }
        val queue = candidates + listOfNotNull(directCandidate)

        val errors = mutableListOf<String>()
        var tried = 0
        var clientErrorStreak = 0
        var skipToDirect = false
        val lastProgressAt = AtomicLong(System.currentTimeMillis())
        val active = ActiveConnections(shouldCancel)

        fun cancelled(nodeId: String?) = DownloadResult(
            false, outFile, if (outFile.exists()) outFile.length() else 0, nodeId, "已取消", true, tried,
            errors = errors.toList(),
            resumable = outFile.exists() && outFile.length() > 0,
        )

        try {
            for ((index, candidate) in queue.withIndex()) {
                val isDirect = directCandidate != null && index == queue.lastIndex
                if (shouldCancel?.invoke() == true) return cancelled(null)
                if (skipToDirect && !isDirect) continue
                if (System.currentTimeMillis() - lastProgressAt.get() > stallBudgetMs) break
                tried++
                onNodeStart?.invoke(candidate.id)
                var attempts = 0
                var restarts = 0
                var nodeError: String? = null
                var nodeClientError = false
                while (attempts < attemptsPerNode) {
                    if (shouldCancel?.invoke() == true) return cancelled(candidate.id)
                    attempts++
                    try {
                        // 每次尝试前确认 .part 和元数据匹配；分块失败/校验失败删过文件后会重新写入基础元数据
                        DownloadFiles.preparePart(outFile, bindingUrl, expectedDigest)
                        val link = if (isDirect) candidate.url else LinkBuilder.build(candidate.url, candidate.urlTemplate, target)
                        val existing = if (outFile.exists()) outFile.length() else 0L
                        val probe = if (parallel > 1 && existing == 0L) {
                            probeRangeTotal(link, connectTimeoutMs, timeoutMs, active)
                        } else null
                        val total = probe?.total
                        if (probe != null) DownloadFiles.recordResponse(outFile, probe.total, probe.etag)
                        if (total != null && total >= MULTI_MIN_BYTES) {
                            fetchMulti(link, outFile, total, parallel, connectTimeoutMs, timeoutMs, active) { written, totalBytes ->
                                lastProgressAt.set(System.currentTimeMillis())
                                onProgress?.invoke(written, totalBytes)
                            }
                        } else {
                            fetchOnce(link, outFile, connectTimeoutMs, timeoutMs, active) { written, totalBytes ->
                                lastProgressAt.set(System.currentTimeMillis())
                                onProgress?.invoke(written, totalBytes)
                            }
                        }
                        val digest = FileHash.sha256(outFile)
                        if (expectedDigest != null && digest != expectedDigest) {
                            DownloadFiles.discardPart(outFile)
                            nodeError = "${candidate.id}: sha256_mismatch"
                            break
                        }
                        return DownloadResult(
                            true, outFile, outFile.length(), candidate.id, null,
                            nodesTried = tried, errors = errors.toList(), sha256 = digest,
                        )
                    } catch (e: RestartNeeded) {
                        // 服务端不认本地那段（416/大小或 ETag 变了），文件已删，同一节点重来一次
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
                    // 镜像连续 4xx 提前收手：有直连兜底就跳过剩余镜像直接试直连
                    if (++clientErrorStreak >= CLIENT_ERROR_STOP) {
                        if (directCandidate != null && !isDirect) skipToDirect = true else break
                    }
                } else {
                    clientErrorStreak = 0
                }
            }
        } finally {
            active.close()
        }
        if (!outFile.exists()) DownloadFiles.metaFile(outFile).delete()
        return DownloadResult(
            false, outFile, if (outFile.exists()) outFile.length() else 0, null,
            errors.lastOrNull() ?: "unknown", nodesTried = tried, errors = errors,
        )
    }

    /**
     * 用 bytes=0-0 探测节点是否支持 Range。支持返回文件总大小与 ETag，不支持返回 null。
     * HTTP 错误照常抛出，让调用方把它记成该节点的失败。
     */
    private fun probeRangeTotal(
        link: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        active: ActiveConnections,
    ): RangeProbe? {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(link).openConnection() as HttpURLConnection
            active.attach(conn)
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "MirrorHub-Android/0.1")
            conn.setRequestProperty("Accept-Encoding", "identity")
            conn.setRequestProperty("Range", "bytes=0-0")
            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag")
            if (code == 206) {
                val contentRange = conn.getHeaderField("Content-Range").orEmpty()
                val total = Regex("bytes 0-0/(\\d+)").find(contentRange)?.groupValues?.getOrNull(1)?.toLongOrNull()
                conn.inputStream.use { it.read() }
                return total?.takeIf { it > 0 }?.let { RangeProbe(it, etag) }
            }
            if (code in 200..299) return null
            if (code == 416) return null
            throw IOException("HTTP $code")
        } finally {
            if (conn != null) {
                active.detach(conn)
            }
        }
    }

    private fun fetchMulti(
        link: String,
        out: File,
        total: Long,
        connections: Int,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        active: ActiveConnections,
        onProgress: ((written: Long, total: Long?) -> Unit)?,
    ) {
        if (out.exists()) out.delete()
        RandomAccessFile(out, "rw").use { it.setLength(total) }
        val chunkSize = ((total + connections - 1) / connections).coerceAtLeast(1)
        val pool = Executors.newFixedThreadPool(connections) { r ->
            Thread(r, "mirrorhub-part").apply { isDaemon = true }
        }
        val failure = AtomicReference<Throwable?>(null)
        val written = AtomicLong(0)
        val progressLock = Any()
        var reported = 0L
        fun report(delta: Long) {
            val sum = written.addAndGet(delta)
            synchronized(progressLock) {
                if (sum == total || sum - reported >= 256 * 1024L) {
                    reported = sum
                    onProgress?.invoke(sum, total)
                }
            }
        }
        val futures = (0 until connections).mapNotNull { index ->
            val start = index * chunkSize
            if (start >= total) return@mapNotNull null
            val end = minOf(total - 1, start + chunkSize - 1)
            pool.submit {
                try {
                    fetchRange(link, out, start, end, connectTimeoutMs, readTimeoutMs, active) { n -> report(n) }
                } catch (t: Throwable) {
                    if (failure.compareAndSet(null, t)) active.abortAll()
                }
            }
        }
        try {
            futures.forEach { future ->
                try {
                    future.get()
                } catch (e: ExecutionException) {
                    failure.compareAndSet(null, e.cause ?: e)
                }
            }
        } finally {
            pool.shutdownNow()
            pool.awaitTermination(2, TimeUnit.SECONDS)
        }
        val error = failure.get()
        if (error != null) {
            DownloadFiles.discardPart(out)
            throw if (error is IOException) error else IOException("${error.javaClass.simpleName} ${error.message.orEmpty()}".trim())
        }
        if (out.length() != total) {
            DownloadFiles.discardPart(out)
            throw IOException("size_mismatch")
        }
    }

    private fun fetchRange(
        link: String,
        out: File,
        start: Long,
        end: Long,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        active: ActiveConnections,
        onData: (Long) -> Unit,
    ) {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(link).openConnection() as HttpURLConnection
            active.attach(conn)
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "MirrorHub-Android/0.1")
            conn.setRequestProperty("Accept-Encoding", "identity")
            conn.setRequestProperty("Range", "bytes=$start-$end")
            val code = conn.responseCode
            if (code != 206) throw IOException("HTTP $code")
            val contentRange = conn.getHeaderField("Content-Range").orEmpty()
            if (!contentRange.startsWith("bytes $start-")) throw IOException("bad_content_range")
            conn.inputStream.use { input ->
                RandomAccessFile(out, "rw").use { raf ->
                    raf.seek(start)
                    val buf = ByteArray(64 * 1024)
                    var pos = start
                    while (pos <= end) {
                        if (active.isCancelled()) throw IOException("cancelled")
                        val want = minOf(buf.size.toLong(), end - pos + 1).toInt()
                        val n = input.read(buf, 0, want)
                        if (n < 0) throw IOException("short_read")
                        raf.write(buf, 0, n)
                        pos += n
                        onData(n.toLong())
                    }
                }
            }
        } finally {
            if (conn != null) active.detach(conn)
        }
    }

    private fun fetchOnce(
        link: String,
        out: File,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        active: ActiveConnections,
        onProgress: ((written: Long, total: Long?) -> Unit)?,
    ) {
        var conn: HttpURLConnection? = null
        try {
            val existing = if (out.exists()) out.length() else 0L
            conn = URL(link).openConnection() as HttpURLConnection
            active.attach(conn)
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "MirrorHub-Android/0.1")
            if (existing > 0) conn.setRequestProperty("Range", "bytes=$existing-")

            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag")
            when {
                code == 416 -> {
                    DownloadFiles.discardPart(out)
                    throw RestartNeeded()
                }
                code !in 200..299 -> throw IOException("HTTP $code")
            }

            val append = code == 206 && existing > 0
            val length = conn.contentLengthLong
            val total = if (length > 0) (if (append) existing + length else length) else null
            if (append) {
                // 续传前核对 .part 记录的来源大小/ETag；变了就整段重下，不能把两个版本拼在一起
                if (!DownloadFiles.canAppend(out, total, etag)) {
                    DownloadFiles.discardPart(out)
                    throw RestartNeeded()
                }
            } else {
                out.delete()
                DownloadFiles.recordResponse(out, total, etag)
            }
            var written = if (append) existing else 0L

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
            if (conn != null) active.detach(conn)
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
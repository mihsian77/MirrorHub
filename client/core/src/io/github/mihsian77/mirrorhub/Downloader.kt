package io.github.mihsian77.mirrorhub

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CompletionService
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorCompletionService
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
    /** 取消后是否留下了可续传的 .part；多连接按分段进度续传，不再清预分配文件 */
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
    private const val RACE_FANOUT = 3
    private const val RACE_GRACE_MS = 120L

    /** 所有镜像节点都失败后直连 GitHub 源站时使用的节点 id，下载路线里据此显示「直连 GitHub」 */
    const val DIRECT_ID = DownloadFailure.DIRECT_NODE_ID

    /** 节点看到的客户端标识，跟版本号走，避免一直报 0.1 */
    const val USER_AGENT = "MirrorHub-Android/0.4.0"

    private data class RangeProbe(val total: Long?, val etag: String?)

    private data class NodeLink(val candidate: Candidate, val link: String, val etag: String?)

    private data class RaceProbeResult(
        val index: Int,
        val candidate: Candidate,
        val link: String,
        val probe: RangeProbe?,
        val error: Exception? = null,
    )

    private data class RaceSelection(
        val primary: NodeLink,
        val primaryProbe: RangeProbe,
        val peers: List<NodeLink>,
        val failed: List<Pair<Candidate, String>>,
    )

    private data class ContentRange(val start: Long, val end: Long, val total: Long?)

    private fun parseContentRange(raw: String?): ContentRange? {
        val match = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)").matchEntire(raw.orEmpty().trim()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        if (end < start) return null
        val totalText = match.groupValues[3]
        val total = if (totalText == "*") null else (totalText.toLongOrNull() ?: return null)
        if (total != null && (total <= 0 || end >= total)) return null
        return ContentRange(start, end, total)
    }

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

        val errors = mutableListOf<String>()
        var tried = 0
        var clientErrorStreak = 0
        var skipToDirect = false
        val lastProgressAt = AtomicLong(System.currentTimeMillis())
        val active = ActiveConnections(shouldCancel)
        val race = if (parallel > 1 && candidates.size >= 2 && !outFile.exists()) {
            racePrimary(target, candidates, connectTimeoutMs, timeoutMs, shouldCancel)
        } else null
        val skippedIds = mutableSetOf<String>()
        if (race != null) {
            race.failed.forEach { (candidate, message) ->
                errors += message
                tried++
                skippedIds += candidate.id
            }
        }
        val orderedMirrors = if (race != null) {
            listOf(race.primary.candidate) + candidates.filter {
                it.id != race.primary.candidate.id && it.id !in skippedIds
            }
        } else candidates
        val queue = orderedMirrors + listOfNotNull(directCandidate)

        fun cancelled(nodeId: String?): DownloadResult {
            val kept = DownloadFiles.resumableBytes(outFile)
            return DownloadResult(
                false, outFile, kept, nodeId, "已取消", true, tried,
                errors = errors.toList(),
                resumable = kept > 0,
            )
        }

        val progressSink: (Long, Long?) -> Unit = { written, totalBytes ->
            lastProgressAt.set(System.currentTimeMillis())
            onProgress?.invoke(written, totalBytes)
        }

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
                var preProbe: RangeProbe? = if (race != null && candidate.id == race.primary.candidate.id) {
                    race.primaryProbe
                } else null
                while (attempts < attemptsPerNode) {
                    if (shouldCancel?.invoke() == true) return cancelled(candidate.id)
                    attempts++
                    try {
                        // 每次尝试前确认 .part 和元数据匹配；分块失败/校验失败删过文件后会重新写入基础元数据
                        DownloadFiles.preparePart(outFile, bindingUrl, expectedDigest)
                        val savedMeta = DownloadFiles.readMeta(outFile)
                        if (savedMeta?.chunks?.isNotEmpty() == true && DownloadFiles.validChunkMeta(outFile) == null) {
                            // 上次多连接进度残缺或文件长度不对，整份重下，别把预分配文件当单流半成品续传
                            DownloadFiles.discardPart(outFile)
                            DownloadFiles.preparePart(outFile, bindingUrl, expectedDigest)
                        }
                        val link = if (isDirect) candidate.url else LinkBuilder.build(candidate.url, candidate.urlTemplate, target)
                        val chunkMeta = DownloadFiles.validChunkMeta(outFile)
                        if (chunkMeta != null) {
                            val total = chunkMeta.totalBytes!!
                            fetchMulti(
                                link, outFile, total, parallel, connectTimeoutMs, timeoutMs, active,
                                chunkMeta.etag, chunkMeta.chunks, progressSink,
                            )
                        } else {
                            val existing = if (outFile.exists()) outFile.length() else 0L
                            val reused = if (existing == 0L) preProbe else null
                            preProbe = null
                            val probe = reused ?: if (parallel > 1 && existing == 0L) {
                                probeRangeTotal(link, connectTimeoutMs, timeoutMs, active)
                            } else null
                            val total = probe?.total
                            val probeEtag = probe?.etag
                            if (probe != null) DownloadFiles.recordResponse(outFile, probe.total, probe.etag)
                            if (total != null && total >= MULTI_MIN_BYTES) {
                                val chunks = buildChunks(total, parallel)
                                if (!DownloadFiles.saveChunks(outFile, chunks)) {
                                    DownloadFiles.discardPart(outFile)
                                    throw IOException("meta_write_failed")
                                }
                                RandomAccessFile(outFile, "rw").use { it.setLength(total) }
                                val strong = strongEtag(probeEtag)
                                val peers = if (reused != null && race != null && strong != null) {
                                    race.peers.filter { it.etag == strong }
                                } else emptyList()
                                if (peers.isEmpty()) {
                                    fetchMulti(
                                        link, outFile, total, parallel, connectTimeoutMs, timeoutMs, active,
                                        probeEtag, chunks, progressSink,
                                    )
                                } else {
                                    val sharedEtag = strong ?: throw IOException("missing_etag")
                                    val nodes = listOf(NodeLink(candidate, link, sharedEtag)) + peers
                                    fetchMultiAcrossNodes(
                                        nodes, outFile, total, parallel, connectTimeoutMs, timeoutMs, active,
                                        sharedEtag, chunks, progressSink,
                                    ) { nodeId, error ->
                                        synchronized(errors) {
                                            if (errors.none { it.startsWith("$nodeId:") }) {
                                                errors += formatNodeError(nodeId, error)
                                            }
                                        }
                                    }
                                }
                            } else {
                                fetchOnce(link, outFile, connectTimeoutMs, timeoutMs, active, progressSink)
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
                        nodeError = formatNodeError(candidate.id, e)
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
            false, outFile, DownloadFiles.resumableBytes(outFile), null,
            errors.lastOrNull() ?: "unknown", nodesTried = tried, errors = errors,
        )
    }

    private fun strongEtag(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (value.startsWith("W/", ignoreCase = true)) null else value
    }

    private fun formatNodeError(nodeId: String, error: Throwable): String =
        "$nodeId: ${error.javaClass.simpleName} ${error.message.orEmpty()}".trim()

    /**
     * 并行探测前几个镜像节点（最多 3 个），优先选择最快可用的 Range 节点。
     * 返回首选节点及总大小/强 ETag 一致的备用节点；没有可用 Range 节点时返回 null，
     * 由原来的顺序回退逻辑继续处理（兼容不支持 Range 的节点与 4xx 早停）。
     */
    private fun racePrimary(
        target: GitHubUrl,
        candidates: List<Candidate>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        shouldCancel: (() -> Boolean)?,
    ): RaceSelection? {
        val fanout = minOf(RACE_FANOUT, candidates.size)
        if (fanout < 2) return null
        val pool = Executors.newFixedThreadPool(fanout) { r ->
            Thread(r, "mirrorhub-probe").apply { isDaemon = true }
        }
        val completion: CompletionService<RaceProbeResult> = ExecutorCompletionService(pool)
        val activeSets = List(fanout) { ActiveConnections(shouldCancel) }
        try {
            for (index in 0 until fanout) {
                val candidate = candidates[index]
                val link = LinkBuilder.build(candidate.url, candidate.urlTemplate, target)
                val probeActive = activeSets[index]
                completion.submit {
                    try {
                        val probe = probeRangeTotal(link, connectTimeoutMs, readTimeoutMs, probeActive)
                        RaceProbeResult(index, candidate, link, probe)
                    } catch (e: Exception) {
                        RaceProbeResult(index, candidate, link, null, e)
                    } finally {
                        probeActive.close()
                    }
                }
            }
            val results = mutableListOf<RaceProbeResult>()
            var best: RaceProbeResult? = null
            var deadline = 0L
            var completed = 0
            val waitCap = (connectTimeoutMs + readTimeoutMs + 1_000L).coerceAtLeast(1_000L)
            while (completed < fanout) {
                if (shouldCancel?.invoke() == true) break
                val timeout = if (best != null) {
                    val left = deadline - System.currentTimeMillis()
                    if (left <= 0L) break
                    left
                } else waitCap
                val future = completion.poll(timeout, TimeUnit.MILLISECONDS) ?: break
                val result = future.get()
                completed++
                results += result
                if (result.probe?.total != null) {
                    if (best == null) {
                        best = result
                        deadline = System.currentTimeMillis() + RACE_GRACE_MS
                    } else if (result.index < best.index) {
                        best = result
                    }
                }
            }
            val primary = best ?: return null
            val primaryProbe = primary.probe ?: return null
            val total = primaryProbe.total ?: return null
            val strong = strongEtag(primaryProbe.etag)
            val peers = if (strong == null) emptyList() else results
                .filter { it.index != primary.index && it.probe?.total == total && strongEtag(it.probe.etag) == strong }
                .sortedBy { it.index }
                .map { NodeLink(it.candidate, it.link, strong) }
            val failed = results
                .filter { it.probe == null && it.error != null }
                .map { it.candidate to formatNodeError(it.candidate.id, it.error!!) }
            return RaceSelection(
                primary = NodeLink(primary.candidate, primary.link, primaryProbe.etag),
                primaryProbe = primaryProbe,
                peers = peers,
                failed = failed,
            )
        } finally {
            pool.shutdownNow()
            activeSets.forEach { it.close() }
        }
    }

    private fun buildChunks(total: Long, connections: Int): List<PartChunk> {
        val count = connections.coerceIn(1, MAX_CONNECTIONS)
        val chunkSize = ((total + count - 1) / count).coerceAtLeast(1)
        return (0 until count).mapNotNull { index ->
            val start = index * chunkSize
            if (start >= total) null else PartChunk(start, minOf(total - 1, start + chunkSize - 1), 0L)
        }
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
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept-Encoding", "identity")
            conn.setRequestProperty("Range", "bytes=0-0")
            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag")
            if (code == 206) {
                val range = parseContentRange(conn.getHeaderField("Content-Range"))
                conn.inputStream.use { it.read() }
                val total = range?.total
                return if (range != null && range.start == 0L && range.end == 0L && total != null && total > 0) {
                    RangeProbe(total, etag)
                } else null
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
        expectedEtag: String?,
        initialChunks: List<PartChunk>,
        onProgress: ((written: Long, total: Long?) -> Unit)?,
    ) {
        if (!out.exists() || out.length() != total) {
            RandomAccessFile(out, "rw").use { it.setLength(total) }
        }
        val progress = java.util.concurrent.atomic.AtomicLongArray(initialChunks.size)
        initialChunks.forEachIndexed { index, chunk -> progress.set(index, chunk.done) }
        val startDone = initialChunks.sumOf { it.done }
        val written = AtomicLong(startDone)
        if (startDone > 0L) onProgress?.invoke(startDone, total)
        val progressLock = Any()
        var reported = startDone
        fun report(delta: Long) {
            val sum = written.addAndGet(delta)
            synchronized(progressLock) {
                if (sum == total || sum - reported >= 256 * 1024L) {
                    reported = sum
                    onProgress?.invoke(sum, total)
                }
            }
        }
        val persistLock = Any()
        var lastPersist = 0L
        fun persist(force: Boolean) {
            val now = System.currentTimeMillis()
            synchronized(persistLock) {
                if (!force && now - lastPersist < 500L) return
                lastPersist = now
                val ok = DownloadFiles.saveChunks(out, initialChunks.mapIndexed { index, chunk ->
                    chunk.copy(done = progress.get(index))
                })
                if (!ok) throw IOException("meta_write_failed")
            }
        }
        val failure = AtomicReference<Throwable?>(null)
        val pending = initialChunks.withIndex().filter { (_, chunk) ->
            chunk.done < chunk.end - chunk.start + 1
        }
        val workerCount = minOf(pending.size, connections.coerceIn(1, MAX_CONNECTIONS)).coerceAtLeast(1)
        val pool = if (pending.isEmpty()) null else Executors.newFixedThreadPool(workerCount) { r ->
            Thread(r, "mirrorhub-part").apply { isDaemon = true }
        }
        val futures = mutableListOf<java.util.concurrent.Future<*>>()
        try {
            for ((index, chunk) in pending) {
                val end = chunk.end
                val start = chunk.start + chunk.done
                futures += pool!!.submit {
                    try {
                        fetchRange(
                            link, out, start, end, total, expectedEtag,
                            connectTimeoutMs, readTimeoutMs, active,
                            requireEtag = false,
                            onData = { n ->
                                progress.addAndGet(index, n)
                                report(n)
                                persist(false)
                            },
                        )
                    } catch (t: Throwable) {
                        if (failure.compareAndSet(null, t)) active.abortAll()
                    }
                }
            }
            futures.forEach { future ->
                try {
                    future.get()
                } catch (e: ExecutionException) {
                    failure.compareAndSet(null, e.cause ?: e)
                }
            }
        } finally {
            pool?.shutdownNow()
            pool?.awaitTermination(2, TimeUnit.SECONDS)
        }
        val error = failure.get()
        if (error != null) {
            if (error is RestartNeeded) {
                DownloadFiles.discardPart(out)
                throw error
            }
            val cancelled = active.isCancelled() || (error is IOException && error.message == "cancelled")
            // 不管是主动取消还是节点/分片中途中止，都先把各分片真实写入量落盘。
            // 保留已完成分片让同节点重试或换节点接着下；只有 RestartNeeded / 最终长度不符才整份丢弃。
            runCatching { persist(true) }
            if (cancelled) {
                if (written.get() <= 0L) DownloadFiles.discardPart(out)
                throw IOException("cancelled")
            }
            throw if (error is IOException) error else IOException("${error.javaClass.simpleName} ${error.message.orEmpty()}".trim())
        }
        persist(true)
        val done = (0 until initialChunks.size).sumOf { progress.get(it) }
        if (done != total || out.length() != total) {
            DownloadFiles.discardPart(out)
            throw IOException("size_mismatch")
        }
    }

    /**
     * 跨节点分片：仅用于总大小与强 ETag 都一致的节点集合。
     * 分片初始按节点轮转分配，单个分片在节点上失败时从已写入位置换下一个节点续传；
     * 所有分片仍共用同一份布局与元数据，最终由上层核对总长度和 SHA-256。
     */
    private fun fetchMultiAcrossNodes(
        nodes: List<NodeLink>,
        out: File,
        total: Long,
        connections: Int,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        active: ActiveConnections,
        expectedEtag: String,
        initialChunks: List<PartChunk>,
        onProgress: ((written: Long, total: Long?) -> Unit)?,
        onNodeError: (String, Throwable) -> Unit,
    ) {
        if (!out.exists() || out.length() != total) {
            RandomAccessFile(out, "rw").use { it.setLength(total) }
        }
        val progress = java.util.concurrent.atomic.AtomicLongArray(initialChunks.size)
        initialChunks.forEachIndexed { index, chunk -> progress.set(index, chunk.done) }
        val startDone = initialChunks.sumOf { it.done }
        val written = AtomicLong(startDone)
        if (startDone > 0L) onProgress?.invoke(startDone, total)
        val progressLock = Any()
        var reported = startDone
        fun report(delta: Long) {
            val sum = written.addAndGet(delta)
            synchronized(progressLock) {
                if (sum == total || sum - reported >= 256 * 1024L) {
                    reported = sum
                    onProgress?.invoke(sum, total)
                }
            }
        }
        val persistLock = Any()
        var lastPersist = 0L
        fun persist(force: Boolean) {
            val now = System.currentTimeMillis()
            synchronized(persistLock) {
                if (!force && now - lastPersist < 500L) return
                lastPersist = now
                val ok = DownloadFiles.saveChunks(out, initialChunks.mapIndexed { index, chunk ->
                    chunk.copy(done = progress.get(index))
                })
                if (!ok) throw IOException("meta_write_failed")
            }
        }
        val failure = AtomicReference<Throwable?>(null)
        val pending = initialChunks.withIndex().filter { (_, chunk) ->
            chunk.done < chunk.end - chunk.start + 1
        }
        val workerCount = minOf(pending.size, connections.coerceIn(1, MAX_CONNECTIONS)).coerceAtLeast(1)
        val pool = if (pending.isEmpty()) null else Executors.newFixedThreadPool(workerCount) { r ->
            Thread(r, "mirrorhub-part").apply { isDaemon = true }
        }
        val futures = mutableListOf<java.util.concurrent.Future<*>>()
        try {
            for ((index, chunk) in pending) {
                futures += pool!!.submit {
                    val nodeOrder = (0 until nodes.size).map { offset -> (index + offset) % nodes.size }
                    var failedAny = false
                    var allRestart = true
                    var lastError: Throwable? = null
                    for (nodeIndex in nodeOrder) {
                        if (failure.get() != null) return@submit
                        if (active.isCancelled()) {
                            failure.compareAndSet(null, IOException("cancelled"))
                            return@submit
                        }
                        val start = chunk.start + progress.get(index)
                        if (start > chunk.end) {
                            failedAny = false
                            lastError = null
                            break
                        }
                        val node = nodes[nodeIndex]
                        try {
                            fetchRange(
                                node.link, out, start, chunk.end, total, expectedEtag,
                                connectTimeoutMs, readTimeoutMs, active,
                                requireEtag = true,
                                onData = { n ->
                                    progress.addAndGet(index, n)
                                    report(n)
                                    persist(false)
                                },
                            )
                            failedAny = false
                            lastError = null
                            break
                        } catch (t: Throwable) {
                            if (failure.get() != null) return@submit
                            if (active.isCancelled()) {
                                failure.compareAndSet(null, IOException("cancelled"))
                                return@submit
                            }
                            failedAny = true
                            if (t !is RestartNeeded) allRestart = false
                            lastError = t
                            onNodeError(node.candidate.id, t)
                        }
                    }
                    if (failedAny) {
                        val error = if (allRestart) RestartNeeded() else lastError ?: IOException("chunk_failed")
                        if (failure.compareAndSet(null, error)) active.abortAll()
                    }
                }
            }
            futures.forEach { future ->
                try {
                    future.get()
                } catch (e: ExecutionException) {
                    failure.compareAndSet(null, e.cause ?: e)
                }
            }
        } finally {
            pool?.shutdownNow()
            pool?.awaitTermination(2, TimeUnit.SECONDS)
        }
        val error = failure.get()
        if (error != null) {
            if (error is RestartNeeded) {
                DownloadFiles.discardPart(out)
                throw error
            }
            val cancelled = active.isCancelled() || (error is IOException && error.message == "cancelled")
            runCatching { persist(true) }
            if (cancelled) {
                if (written.get() <= 0L) DownloadFiles.discardPart(out)
                throw IOException("cancelled")
            }
            throw if (error is IOException) error else IOException("${error.javaClass.simpleName} ${error.message.orEmpty()}".trim())
        }
        persist(true)
        val done = (0 until initialChunks.size).sumOf { progress.get(it) }
        if (done != total || out.length() != total) {
            DownloadFiles.discardPart(out)
            throw IOException("size_mismatch")
        }
    }

    private fun fetchRange(
        link: String,
        out: File,
        start: Long,
        end: Long,
        expectedTotal: Long,
        expectedEtag: String?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        active: ActiveConnections,
        requireEtag: Boolean = false,
        onData: (Long) -> Unit,
    ) {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(link).openConnection() as HttpURLConnection
            active.attach(conn)
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept-Encoding", "identity")
            conn.setRequestProperty("Range", "bytes=$start-$end")
            val code = conn.responseCode
            if (code == 416) throw RestartNeeded()
            if (code != 206) throw IOException("HTTP $code")
            val responseEtag = conn.getHeaderField("ETag")?.takeIf { it.isNotBlank() }
            if (!expectedEtag.isNullOrBlank() && (requireEtag || responseEtag != null) && responseEtag != expectedEtag) {
                throw RestartNeeded()
            }
            val contentRange = conn.getHeaderField("Content-Range").orEmpty().trim()
            val match = Regex("bytes (\\d+)-(\\d+)/(\\d+)").matchEntire(contentRange)
                ?: throw IOException("bad_content_range")
            val rangeStart = match.groupValues[1].toLong()
            val rangeEnd = match.groupValues[2].toLong()
            val rangeTotal = match.groupValues[3].toLong()
            if (rangeStart != start || rangeTotal != expectedTotal) throw RestartNeeded()
            if (rangeEnd != end) throw IOException("bad_content_range")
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
            conn.setRequestProperty("User-Agent", USER_AGENT)
            if (existing > 0) conn.setRequestProperty("Range", "bytes=$existing-")

            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag")?.takeIf { it.isNotBlank() }
            when {
                code == 416 -> {
                    DownloadFiles.discardPart(out)
                    throw RestartNeeded()
                }
                code !in 200..299 -> throw IOException("HTTP $code")
            }
            val length = conn.contentLengthLong
            val append: Boolean
            val total: Long?
            val expectedBytes: Long?
            if (code == 206) {
                val range = parseContentRange(conn.getHeaderField("Content-Range"))
                if (range == null) {
                    DownloadFiles.discardPart(out)
                    throw IOException("bad_content_range")
                }
                if (range.start != existing) {
                    DownloadFiles.discardPart(out)
                    throw RestartNeeded()
                }
                val rangeTotal = range.total
                if (rangeTotal == null) {
                    // 不知道文件总大小就无法确认收到的这段是不是完整文件，宁可判失败重试
                    DownloadFiles.discardPart(out)
                    throw IOException("bad_content_range")
                }
                val rangeLength = range.end - range.start + 1
                if (length >= 0 && length != rangeLength) {
                    DownloadFiles.discardPart(out)
                    throw IOException("bad_content_range")
                }
                if (range.end != rangeTotal - 1) {
                    // 服务端只给了一段而非到文件末尾，保留已写部分，下一次从新偏移续传
                    throw IOException("partial_content_range")
                }
                if (existing > 0) {
                    // 续传前核对 .part 记录的来源大小/ETag；变了就整段重下，不能把两个版本拼在一起
                    if (!DownloadFiles.canAppend(out, rangeTotal, etag)) {
                        DownloadFiles.discardPart(out)
                        throw RestartNeeded()
                    }
                    append = true
                } else {
                    out.delete()
                    DownloadFiles.recordResponse(out, rangeTotal, etag, replace = true)
                    append = false
                }
                total = rangeTotal
                expectedBytes = rangeLength
            } else {
                // 200 等完整响应：服务端忽略了 Range，必须丢掉旧片段从头写
                out.delete()
                total = length.takeIf { it >= 0 }
                expectedBytes = total
                DownloadFiles.recordResponse(out, total, etag, replace = true)
                append = false
            }
            val startOffset = if (append) existing else 0L
            var received = 0L

            conn.inputStream.use { input ->
                FileOutputStream(out, append).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        received += n
                        onProgress?.invoke(startOffset + received, total)
                    }
                }
            }
            val finalLength = out.length()
            if (expectedBytes != null && received != expectedBytes) throw IOException("short_read")
            val expectedFinal = total ?: (startOffset + (expectedBytes ?: received))
            if (finalLength != expectedFinal) throw IOException("size_mismatch")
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
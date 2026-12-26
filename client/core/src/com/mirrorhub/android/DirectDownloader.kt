package com.mirrorhub.android

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException

/** 直链探测/下载的错误，只携带固定错误码，不把带 query 的 URL 塞进消息。 */
class DirectException(val code: String) : IOException(code)

/**
 * 非 GitHub HTTP(S) 直链下载：只连用户粘贴的源站，不走镜像节点、不带 GitHub Token。
 * 复用 DownloadFiles 的 .part/.meta 规则；HEAD 探测失败回退 Range；支持 Range 且文件够大才分片（最多 4 连接）。
 * 重定向逐跳校验协议与主机解析结果，拒绝本机/局域网/链路本地地址。
 */
object DirectDownloader {

    private const val ID = DownloadFailure.SOURCE_DIRECT_NODE_ID
    private const val MAX_REDIRECTS = 5
    private const val MAX_CONNECTIONS = 4
    private const val MULTI_MIN_BYTES = 1_000_000L
    private const val DEFAULT_STALL_BUDGET_MS = 120_000L
    private const val BUFFER = 64 * 1024
    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    private const val USER_AGENT = Downloader.USER_AGENT

    private class RangeRestartSignal : Exception()

    private data class Opened(val conn: HttpURLConnection, val url: String, val host: String)

    /** 仅测试使用：让本地 HTTP 测试服务器通过地址校验；应用层不可见。 */
    internal var testAddressResolver: ((String) -> Array<InetAddress>)? = null

    private data class ContentRange(val start: Long, val end: Long, val total: Long?)

    private class ConnectionTracker(private val shouldCancel: (() -> Boolean)?) {
        private val conns = Collections.newSetFromMap(ConcurrentHashMap<HttpURLConnection, Boolean>())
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
            name = "mirrorhub-direct-cancel"
            start()
        } else null

        fun isCancelled(): Boolean = shouldCancel?.invoke() == true

        fun attach(conn: HttpURLConnection) {
            if (isCancelled()) throw DirectException(DirectFailure.CANCELLED)
            conns.add(conn)
            if (isCancelled()) throw DirectException(DirectFailure.CANCELLED)
        }

        fun release(conn: HttpURLConnection) {
            conns.remove(conn)
            runCatching { conn.disconnect() }
        }

        fun abortAll() {
            conns.forEach { runCatching { it.disconnect() } }
        }

        fun close() {
            done.set(true)
            watcher?.interrupt()
            abortAll()
        }
    }

    fun errorCode(e: Throwable): String = when (e) {
        is DirectException -> e.code
        is SocketTimeoutException -> DirectFailure.TIMEOUT
        is UnknownHostException -> DirectFailure.DNS_FAILED
        is SSLException -> DirectFailure.TLS_FAILED
        else -> DirectFailure.CONNECT_FAILED
    }

    private fun httpError(code: Int): DirectException = DirectException("http_$code")

    /** 公开给界面/测试的探测入口；失败抛 DirectException。 */
    fun probe(
        url: String,
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 20_000,
        shouldCancel: (() -> Boolean)? = null,
    ): DirectProbe = probeInternal(url.trim(), connectTimeoutMs, readTimeoutMs, shouldCancel)

    private fun probeInternal(
        url: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        shouldCancel: (() -> Boolean)?,
    ): DirectProbe {
        val parsed = DirectLink.parseHttp(url) ?: throw DirectException(DirectFailure.INVALID_URL)
        val nonFallback = setOf(
            DirectFailure.CANCELLED, DirectFailure.BLOCKED_HOST, DirectFailure.DNS_FAILED,
            DirectFailure.TLS_FAILED, DirectFailure.BAD_REDIRECT, DirectFailure.TOO_MANY_REDIRECTS,
            DirectFailure.HTML_PAGE,
        )
        val headError = try {
            val head = probeHead(parsed.url, connectTimeoutMs, readTimeoutMs, shouldCancel)
            // 某些源站 HEAD 返回 0 或不给长度；再发一次 Range 探测核实，避免把实际非空文件当成空文件
            if (head.size == null || head.size == 0L) {
                return try {
                    probeRange(parsed.url, connectTimeoutMs, readTimeoutMs, shouldCancel)
                } catch (e: DirectException) {
                    if (e.code in nonFallback) throw e
                    head
                }
            }
            return head
        } catch (e: DirectException) {
            e
        }
        if (headError.code in nonFallback) throw headError
        return probeRange(parsed.url, connectTimeoutMs, readTimeoutMs, shouldCancel)
    }

    private fun probeHead(
        url: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        shouldCancel: (() -> Boolean)?,
    ): DirectProbe {
        val tracker = ConnectionTracker(shouldCancel)
        var conn: HttpURLConnection? = null
        try {
            val opened = openFollowing(url, "HEAD", null, connectTimeoutMs, readTimeoutMs, tracker)
            conn = opened.conn
            val code = conn.responseCode
            if (code !in 200..299) throw httpError(code)
            return buildProbe(url, opened, parseContentLength(conn), acceptRanges(conn))
        } catch (e: Exception) {
            if (tracker.isCancelled()) throw DirectException(DirectFailure.CANCELLED)
            if (e is DirectException) throw e
            throw DirectException(errorCode(e))
        } finally {
            conn?.let { tracker.release(it) }
            tracker.close()
        }
    }

    private fun probeRange(
        url: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        shouldCancel: (() -> Boolean)?,
    ): DirectProbe {
        val tracker = ConnectionTracker(shouldCancel)
        var conn: HttpURLConnection? = null
        try {
            val opened = openFollowing(url, "GET", "bytes=0-0", connectTimeoutMs, readTimeoutMs, tracker)
            conn = opened.conn
            return when (val code = conn.responseCode) {
                206 -> {
                    val range = parseContentRange(conn.getHeaderField("Content-Range"))
                        ?: throw DirectException(DirectFailure.RANGE_MISMATCH)
                    if (range.start != 0L) throw DirectException(DirectFailure.RANGE_MISMATCH)
                    buildProbe(url, opened, range.total, true)
                }
                200 -> buildProbe(url, opened, parseContentLength(conn), false)
                416 -> {
                    val m = Regex("bytes \\*/(\\d+)").find(conn.getHeaderField("Content-Range").orEmpty())
                    if (m?.groupValues?.get(1)?.toLongOrNull() == 0L) buildProbe(url, opened, 0L, false)
                    else throw httpError(416)
                }
                else -> throw httpError(code)
            }
        } catch (e: Exception) {
            if (tracker.isCancelled()) throw DirectException(DirectFailure.CANCELLED)
            if (e is DirectException) throw e
            throw DirectException(errorCode(e))
        } finally {
            conn?.let { tracker.release(it) }
            tracker.close()
        }
    }

    private fun buildProbe(url: String, opened: Opened, size: Long?, range: Boolean): DirectProbe {
        val conn = opened.conn
        val contentType = conn.contentType
        val disposition = conn.getHeaderField("Content-Disposition")
        if (DirectLink.isHtmlResponse(contentType, disposition)) throw DirectException(DirectFailure.HTML_PAGE)
        val name = DirectLink.fileNameFromDisposition(disposition)
            ?: DirectLink.fileNameFromUrl(opened.url)
            ?: DirectLink.FALLBACK_NAME
        return DirectProbe(
            url = url,
            finalUrl = opened.url,
            host = opened.host,
            fileName = name,
            size = size?.takeIf { it >= 0 },
            acceptRanges = range,
            etag = conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotEmpty() },
            lastModified = conn.getHeaderField("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() },
            contentType = contentType,
        )
    }

    private fun parseContentLength(conn: HttpURLConnection): Long? =
        conn.getHeaderField("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it >= 0 }

    private fun acceptRanges(conn: HttpURLConnection): Boolean =
        conn.getHeaderField("Accept-Ranges")
            ?.split(',')
            ?.any { it.trim().equals("bytes", ignoreCase = true) } == true

    private fun parseContentRange(raw: String?): ContentRange? {
        val m = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)").matchEntire(raw.orEmpty().trim()) ?: return null
        val start = m.groupValues[1].toLongOrNull() ?: return null
        val end = m.groupValues[2].toLongOrNull() ?: return null
        if (end < start) return null
        val totalText = m.groupValues[3]
        val total = if (totalText == "*") null else (totalText.toLongOrNull() ?: return null)
        if (total != null && (total <= 0 || end >= total)) return null
        return ContentRange(start, end, total)
    }

    private fun validateHost(host: String) {
        if (DirectLink.isBlockedHostName(host)) throw DirectException(DirectFailure.BLOCKED_HOST)
        val addresses = try {
            testAddressResolver?.invoke(host) ?: InetAddress.getAllByName(host)
        } catch (e: Exception) {
            throw DirectException(DirectFailure.DNS_FAILED)
        }
        if (addresses.isEmpty() || addresses.any { DirectLink.isBlockedAddress(it) }) {
            throw DirectException(DirectFailure.BLOCKED_HOST)
        }
    }

    private fun openFollowing(
        rawUrl: String,
        method: String,
        range: String?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        tracker: ConnectionTracker,
        redirectCount: Int = 0,
    ): Opened {
        if (tracker.isCancelled()) throw DirectException(DirectFailure.CANCELLED)
        val parsed = DirectLink.parseHttp(rawUrl) ?: throw DirectException(
            if (redirectCount == 0) DirectFailure.INVALID_URL else DirectFailure.BAD_REDIRECT,
        )
        validateHost(parsed.host)
        val conn = try {
            (URL(parsed.url).openConnection() as? HttpURLConnection)
                ?: throw DirectException(DirectFailure.INVALID_URL)
        } catch (e: DirectException) {
            throw e
        } catch (e: Exception) {
            throw DirectException(if (redirectCount == 0) DirectFailure.CONNECT_FAILED else DirectFailure.BAD_REDIRECT)
        }
        try {
            conn.requestMethod = method
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept-Encoding", "identity")
            if (range != null) conn.setRequestProperty("Range", range)
            tracker.attach(conn)
            val code = conn.responseCode
            if (code in REDIRECT_CODES) {
                val location = conn.getHeaderField("Location")?.trim().orEmpty()
                if (location.isEmpty()) throw DirectException(DirectFailure.BAD_REDIRECT)
                if (redirectCount >= MAX_REDIRECTS) throw DirectException(DirectFailure.TOO_MANY_REDIRECTS)
                val next = try {
                    URI(parsed.url).resolve(location).toString()
                } catch (e: Exception) {
                    throw DirectException(DirectFailure.BAD_REDIRECT)
                }
                val nextParsed = DirectLink.parseHttp(next) ?: throw DirectException(DirectFailure.BAD_REDIRECT)
                tracker.release(conn)
                return openFollowing(
                    nextParsed.url, method, range, connectTimeoutMs, readTimeoutMs, tracker, redirectCount + 1,
                )
            }
            return Opened(conn, parsed.url, parsed.displayHost)
        } catch (e: Exception) {
            tracker.release(conn)
            if (e is DirectException) throw e
            if (tracker.isCancelled()) throw DirectException(DirectFailure.CANCELLED)
            throw DirectException(errorCode(e))
        }
    }

    /** 直链下载主入口；接口形状对齐 Downloader.download，便于 MainViewModel 复用队列逻辑。 */
    fun download(
        url: String,
        outFile: File,
        timeoutMs: Int = 20_000,
        connectTimeoutMs: Int = minOf(8_000, timeoutMs),
        stallBudgetMs: Long = DEFAULT_STALL_BUDGET_MS,
        expectedSha256: String? = null,
        expectedBytes: Long? = null,
        connections: Int = 1,
        onProgress: ((Long, Long?) -> Unit)? = null,
        onNodeStart: ((String) -> Unit)? = null,
        shouldCancel: (() -> Boolean)? = null,
    ): DownloadResult {
        onNodeStart?.invoke(ID)
        outFile.parentFile?.mkdirs()
        val digest = FileHash.normalizeSha256(expectedSha256)
        val original = url.trim()
        val requestUrl = DirectLink.parseHttp(original)?.url
            ?: return failure(outFile, ID, DirectFailure.INVALID_URL, 0)
        var forceNoRange = false
        for (attempt in 0..1) {
            val tracker = ConnectionTracker(shouldCancel)
            try {
                if (tracker.isCancelled()) return cancelled(outFile, ID, 0)
                val probe = try {
                    probeInternal(requestUrl, connectTimeoutMs, timeoutMs, shouldCancel)
                } catch (e: Exception) {
                    if (tracker.isCancelled()) return cancelled(outFile, ID, 0)
                    return failure(outFile, ID, errorCode(e), DownloadFiles.resumableBytes(outFile))
                }
                if (expectedBytes != null && expectedBytes > 0 && probe.size != null &&
                    probe.size != expectedBytes
                ) {
                    return failure(outFile, ID, DirectFailure.RANGE_MISMATCH, 0)
                }
                val result = try {
                    downloadWithProbe(
                        probe, original, outFile, digest, expectedBytes, forceNoRange, connections,
                        connectTimeoutMs, timeoutMs, stallBudgetMs, tracker, onProgress,
                    )
                } catch (signal: RangeRestartSignal) {
                    null
                }
                if (result != null) return result
                DownloadFiles.discardPart(outFile)
                if (attempt == 1) return failure(outFile, ID, DirectFailure.RANGE_MISMATCH, 0)
                forceNoRange = true
            } finally {
                tracker.close()
            }
        }
        return failure(outFile, ID, DirectFailure.RANGE_MISMATCH, 0)
    }

    private fun downloadWithProbe(
        probe: DirectProbe,
        originalUrl: String,
        outFile: File,
        digest: String?,
        expectedBytes: Long?,
        forceNoRange: Boolean,
        connections: Int,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        stallBudgetMs: Long,
        tracker: ConnectionTracker,
        onProgress: ((Long, Long?) -> Unit)?,
    ): DownloadResult {
        val total = probe.size?.takeIf { it >= 0 }
        val rangeCapable = probe.acceptRanges && total != null && total > 0 && !forceNoRange
        if (rangeCapable) {
            val existingChunkMeta = DownloadFiles.validChunkMeta(outFile)
            val resumed = DownloadFiles.preparePart(outFile, originalUrl, digest)
            if (resumed) {
                // 多连接 .part 预分配后长度就等于总长，不能拿单流的长度检查；改为核对同一分片布局与 ETag
                val sameMultiLayout = existingChunkMeta != null && existingChunkMeta.totalBytes == total
                val oldEtag = existingChunkMeta?.etag?.takeIf { it.isNotBlank() }
                val newEtag = probe.etag?.takeIf { it.isNotBlank() }
                val etagOk = !(oldEtag != null && newEtag != null && oldEtag != newEtag)
                val singleMeta = if (!sameMultiLayout) DownloadFiles.readMeta(outFile) else null
                if (!sameMultiLayout && outFile.length() == total && singleMeta?.totalBytes == total) {
                    val oldSingle = singleMeta.etag?.takeIf { it.isNotBlank() }
                    val sameVersion = !(oldSingle != null && newEtag != null && oldSingle != newEtag)
                    if (sameVersion) return finishFile(outFile, ID, digest, expectedBytes)
                }
                val canContinue = if (sameMultiLayout) {
                    etagOk
                } else {
                    DownloadFiles.canAppend(outFile, total, probe.etag)
                }
                if (!canContinue) {
                    DownloadFiles.discardPart(outFile)
                    DownloadFiles.preparePart(outFile, originalUrl, digest)
                    DownloadFiles.recordResponse(outFile, total, probe.etag, replace = true)
                } else if (sameMultiLayout) {
                    DownloadFiles.recordResponse(outFile, total, probe.etag)
                }
            } else {
                DownloadFiles.recordResponse(outFile, total, probe.etag, replace = true)
            }
        } else {
            DownloadFiles.discardPart(outFile)
            DownloadFiles.preparePart(outFile, originalUrl, digest)
            DownloadFiles.recordResponse(outFile, probe.size, probe.etag, replace = true)
        }
        if (tracker.isCancelled()) return cancelled(outFile, ID, 0)

        if (rangeCapable && total != null) {
            val validMeta = DownloadFiles.validChunkMeta(outFile)
            val parallel = connections.coerceIn(1, MAX_CONNECTIONS)
            val canMulti = total >= MULTI_MIN_BYTES && (parallel > 1 || validMeta != null)
            if (canMulti) {
                val chunks = if (validMeta != null && validMeta.totalBytes == total) {
                    validMeta.chunks
                } else {
                    val fresh = buildChunks(total, parallel.coerceAtLeast(2))
                    try {
                        RandomAccessFile(outFile, "rw").use { it.setLength(total) }
                    } catch (e: IOException) {
                        DownloadFiles.discardPart(outFile)
                        return failure(outFile, ID, DirectFailure.WRITE_FAILED, 0)
                    }
                    if (!DownloadFiles.saveChunks(outFile, fresh)) {
                        DownloadFiles.discardPart(outFile)
                        return failure(outFile, ID, DirectFailure.WRITE_FAILED, 0)
                    }
                    fresh
                }
                return runMulti(
                    probe, outFile, total, chunks, digest, expectedBytes, connectTimeoutMs, readTimeoutMs,
                    stallBudgetMs, tracker, onProgress,
                )
            }
        }

        // 之前的 .part 若是多连接预分配布局，转单流前先清掉，避免把预分配空洞当已下载。
        if (DownloadFiles.readMeta(outFile)?.chunks?.isNotEmpty() == true) {
            DownloadFiles.discardPart(outFile)
            DownloadFiles.preparePart(outFile, originalUrl, digest)
            DownloadFiles.recordResponse(outFile, probe.size, probe.etag, replace = true)
        }

        var offset = 0L
        if (rangeCapable) {
            val existing = outFile.takeIf { it.isFile }?.length() ?: 0L
            if (total != null && existing > total) {
                DownloadFiles.discardPart(outFile)
                DownloadFiles.preparePart(outFile, originalUrl, digest)
                DownloadFiles.recordResponse(outFile, total, probe.etag, replace = true)
            } else {
                offset = existing
            }
            if (total != null && offset == total && total > 0) return finishFile(outFile, ID, digest, expectedBytes)
        }
        val requestUrl = probe.finalUrl.ifBlank { probe.url }
        return runSingle(
            probe, requestUrl, outFile, digest, offset, rangeCapable, expectedBytes,
            connectTimeoutMs, readTimeoutMs, stallBudgetMs, tracker, onProgress,
        )
    }

    private fun buildChunks(total: Long, parts: Int): List<PartChunk> {
        val n = parts.coerceIn(1, MAX_CONNECTIONS)
        val base = total / n
        val rem = total % n
        var cursor = 0L
        return (0 until n).mapNotNull { i ->
            val length = base + if (i < rem) 1 else 0
            if (length <= 0) return@mapNotNull null
            val start = cursor
            val end = start + length - 1
            cursor = end + 1
            PartChunk(start = start, end = end, done = 0)
        }
    }

    private fun validatorChanged(conn: HttpURLConnection, probe: DirectProbe): Boolean {
        val oldEtag = probe.etag?.trim()?.takeIf { it.isNotEmpty() }
        val newEtag = conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotEmpty() }
        if (oldEtag != null && newEtag != null && oldEtag != newEtag) return true
        val oldMod = probe.lastModified?.trim()?.takeIf { it.isNotEmpty() }
        val newMod = conn.getHeaderField("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }
        if (oldEtag == null && newEtag == null && oldMod != null && newMod != null && oldMod != newMod) return true
        return false
    }

    private fun checkHtml(conn: HttpURLConnection) {
        if (DirectLink.isHtmlResponse(conn.contentType, conn.getHeaderField("Content-Disposition"))) {
            throw DirectException(DirectFailure.HTML_PAGE)
        }
    }

    private fun runSingle(
        probe: DirectProbe,
        requestUrl: String,
        outFile: File,
        digest: String?,
        startOffset: Long,
        sendRange: Boolean,
        expectedBytes: Long?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        stallBudgetMs: Long,
        tracker: ConnectionTracker,
        onProgress: ((Long, Long?) -> Unit)?,
    ): DownloadResult {
        val total = probe.size?.takeIf { it >= 0 }
        var resumeCapable = sendRange && startOffset > 0
        var conn: HttpURLConnection? = null
        var written = startOffset
        try {
            val opened = openFollowing(
                requestUrl, "GET", if (sendRange) "bytes=$startOffset-" else null,
                connectTimeoutMs, readTimeoutMs, tracker,
            )
            conn = opened.conn
            val code = conn.responseCode
            if (code == 206) {
                if (!sendRange) throw RangeRestartSignal()
                val range = parseContentRange(conn.getHeaderField("Content-Range")) ?: throw RangeRestartSignal()
                if (range.start != startOffset) throw RangeRestartSignal()
                val rangeTotal = range.total ?: throw RangeRestartSignal()
                if (total != null && rangeTotal != total) throw RangeRestartSignal()
                if (range.end >= rangeTotal) throw RangeRestartSignal()
                if (validatorChanged(conn, probe)) throw RangeRestartSignal()
                checkHtml(conn)
                if (startOffset > 0 && outFile.length() != startOffset) throw RangeRestartSignal()
                resumeCapable = true
                val fileTotal = total ?: rangeTotal
                val input = conn.inputStream
                written = try {
                    copyBody(input, outFile, append = startOffset > 0, start = startOffset, total = fileTotal,
                        stallBudgetMs, tracker, onProgress)
                } catch (e: IOException) {
                    if (e is DirectException) throw e
                    throw DirectException(DirectFailure.WRITE_FAILED)
                }
                if (written != fileTotal) {
                    if (!resumeCapable) DownloadFiles.discardPart(outFile)
                    return failure(outFile, ID, DirectFailure.SIZE_MISMATCH, if (resumeCapable) DownloadFiles.resumableBytes(outFile) else 0)
                }
                return finishFile(outFile, ID, digest, expectedBytes)
            }
            if (code == 200) {
                if (startOffset > 0 && sendRange) throw RangeRestartSignal()
                checkHtml(conn)
                val respLen = parseContentLength(conn)
                if (total != null && respLen != null && respLen != total) throw RangeRestartSignal()
                if (sendRange && validatorChanged(conn, probe)) throw RangeRestartSignal()
                resumeCapable = false
                val expected = total ?: respLen
                val input = conn.inputStream
                written = try {
                    copyBody(input, outFile, append = false, start = 0, total = expected,
                        stallBudgetMs, tracker, onProgress)
                } catch (e: IOException) {
                    if (e is DirectException) throw e
                    throw DirectException(DirectFailure.WRITE_FAILED)
                }
                if (expected != null && written != expected) {
                    DownloadFiles.discardPart(outFile)
                    return failure(outFile, ID, DirectFailure.SIZE_MISMATCH, 0)
                }
                return finishFile(outFile, ID, digest, expectedBytes)
            }
            if (code == 416) {
                if (startOffset > 0 && total != null && startOffset >= total && outFile.length() == total) {
                    return finishFile(outFile, ID, digest, expectedBytes)
                }
                throw RangeRestartSignal()
            }
            throw httpError(code)
        } catch (e: RangeRestartSignal) {
            throw e
        } catch (e: Exception) {
            if (tracker.isCancelled()) {
                if (!resumeCapable) DownloadFiles.discardPart(outFile)
                return cancelled(outFile, ID, written)
            }
            val code = errorCode(e)
            if (!resumeCapable) DownloadFiles.discardPart(outFile)
            val kept = if (resumeCapable) DownloadFiles.resumableBytes(outFile) else 0L
            return failure(outFile, ID, code, kept)
        } finally {
            conn?.let { tracker.release(it) }
        }
    }

    /** 单流写入 .part；写入异常统一映射为 write_failed，避免把磁盘问题报成网络失败。 */
    private fun copyBody(
        input: InputStream,
        outFile: File,
        append: Boolean,
        start: Long,
        total: Long?,
        stallBudgetMs: Long,
        tracker: ConnectionTracker,
        onProgress: ((Long, Long?) -> Unit)?,
    ): Long {
        val out = try {
            FileOutputStream(outFile, append)
        } catch (e: Exception) {
            runCatching { input.close() }
            throw DirectException(DirectFailure.WRITE_FAILED)
        }
        out.use { stream ->
            val buf = ByteArray(BUFFER)
            var written = start
            var lastReportAt = 0L
            var lastActivity = System.currentTimeMillis()
            try {
                while (true) {
                    if (tracker.isCancelled()) throw DirectException(DirectFailure.CANCELLED)
                    val now = System.currentTimeMillis()
                    if (now - lastActivity > stallBudgetMs) throw DirectException(DirectFailure.TIMEOUT)
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n == 0) continue
                    if (total != null && written + n > total) throw RangeRestartSignal()
                    try {
                        stream.write(buf, 0, n)
                    } catch (e: IOException) {
                        throw DirectException(DirectFailure.WRITE_FAILED)
                    }
                    written += n
                    lastActivity = System.currentTimeMillis()
                    if (lastActivity - lastReportAt >= 250) {
                        lastReportAt = lastActivity
                        onProgress?.invoke(written, total)
                    }
                }
                runCatching { stream.flush() }
                onProgress?.invoke(written, total)
                return written
            } finally {
                runCatching { input.close() }
            }
        }
    }

    private fun runMulti(
        probe: DirectProbe,
        outFile: File,
        total: Long,
        chunks: List<PartChunk>,
        digest: String?,
        expectedBytes: Long?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        stallBudgetMs: Long,
        tracker: ConnectionTracker,
        onProgress: ((Long, Long?) -> Unit)?,
    ): DownloadResult {
        if (outFile.length() != total) throw RangeRestartSignal()
        val n = chunks.size
        val done = AtomicLongArray(n)
        for (i in 0 until n) {
            val len = chunks[i].end - chunks[i].start + 1
            done.set(i, chunks[i].done.coerceIn(0L, len))
        }
        val failure = AtomicReference<String?>(null)
        val lastProgressAt = AtomicLong(System.currentTimeMillis())
        val requestUrl = probe.finalUrl.ifBlank { probe.url }
        val pool = Executors.newFixedThreadPool(minOf(n, MAX_CONNECTIONS).coerceAtLeast(1)) { r ->
            Thread(r, "mirrorhub-direct-part").apply { isDaemon = true }
        }
        val futures = ArrayList<Future<*>>()
        for (i in chunks.indices) {
            val chunk = chunks[i]
            val len = chunk.end - chunk.start + 1
            if (done.get(i) >= len) continue
            futures += pool.submit {
                var conn: HttpURLConnection? = null
                var input: InputStream? = null
                try {
                    if (tracker.isCancelled()) return@submit
                    val start = chunk.start + done.get(i)
                    val opened = openFollowing(
                        requestUrl, "GET", "bytes=$start-${chunk.end}",
                        connectTimeoutMs, readTimeoutMs, tracker,
                    )
                    conn = opened.conn
                    val code = conn.responseCode
                    if (code != 206) {
                        if (code in 200..299) throw DirectException(DirectFailure.RANGE_MISMATCH)
                        throw httpError(code)
                    }
                    val range = parseContentRange(conn.getHeaderField("Content-Range"))
                        ?: throw DirectException(DirectFailure.RANGE_MISMATCH)
                    if (range.start != start || range.end != chunk.end ||
                        range.total != total || validatorChanged(conn, probe)
                    ) throw DirectException(DirectFailure.RANGE_MISMATCH)
                    checkHtml(conn)
                    input = conn.inputStream
                    RandomAccessFile(outFile, "rw").use { raf ->
                        val buf = ByteArray(BUFFER)
                        var written = start
                        while (written <= chunk.end) {
                            if (tracker.isCancelled()) throw DirectException(DirectFailure.CANCELLED)
                            val remaining = (chunk.end - written + 1).coerceAtMost(BUFFER.toLong()).toInt()
                            val read = input.read(buf, 0, remaining)
                            if (read < 0) break
                            if (read == 0) continue
                            raf.seek(written)
                            raf.write(buf, 0, read)
                            written += read
                            done.set(i, written - chunk.start)
                            lastProgressAt.set(System.currentTimeMillis())
                        }
                        if (written != chunk.end + 1) throw DirectException(DirectFailure.SIZE_MISMATCH)
                    }
                } catch (e: Exception) {
                    if (tracker.isCancelled()) return@submit
                    if (failure.get() != null) return@submit
                    val code = if (e is DirectException) e.code else errorCode(e)
                    failure.compareAndSet(null, code)
                    tracker.abortAll()
                } finally {
                    runCatching { input?.close() }
                    conn?.let { tracker.release(it) }
                }
            }
        }
        try {
            var lastSave = 0L
            while (true) {
                if (tracker.isCancelled()) {
                    tracker.abortAll()
                    break
                }
                if (failure.get() != null) tracker.abortAll()
                val allDone = futures.all { it.isDone }
                val now = System.currentTimeMillis()
                if (now - lastProgressAt.get() > stallBudgetMs) {
                    if (failure.compareAndSet(null, DirectFailure.TIMEOUT)) tracker.abortAll()
                }
                if (now - lastSave >= 500 || allDone) {
                    val snapshot = chunks.mapIndexed { i, c ->
                        c.copy(done = done.get(i).coerceIn(0L, c.end - c.start + 1))
                    }
                    DownloadFiles.saveChunks(outFile, snapshot)
                    onProgress?.invoke(snapshot.sumOf { it.done }, total)
                    lastSave = now
                }
                if (allDone) break
                try {
                    Thread.sleep(120)
                } catch (_: InterruptedException) {
                    break
                }
            }
            if (tracker.isCancelled() || failure.get() != null) {
                for (f in futures) runCatching { f.get(1500, TimeUnit.MILLISECONDS) }
            } else {
                for (f in futures) {
                    try {
                        f.get()
                    } catch (e: ExecutionException) {
                        failure.compareAndSet(null, errorCode(e.cause ?: e))
                    }
                }
            }
            val snapshot = chunks.mapIndexed { i, c ->
                c.copy(done = done.get(i).coerceIn(0L, c.end - c.start + 1))
            }
            DownloadFiles.saveChunks(outFile, snapshot)
            val sum = snapshot.sumOf { it.done }
            onProgress?.invoke(sum, total)
            if (tracker.isCancelled()) {
                val kept = DownloadFiles.resumableBytes(outFile)
                return DownloadResult(
                    false, outFile, kept, ID, DirectFailure.CANCELLED, cancelled = true,
                    nodesTried = 1, errors = emptyList(), resumable = kept > 0,
                )
            }
            val code = failure.get()
            if (code != null) {
                if (code == DirectFailure.RANGE_MISMATCH) throw RangeRestartSignal()
                return failure(outFile, ID, code, DownloadFiles.resumableBytes(outFile))
            }
            if (sum != total) return failure(outFile, ID, DirectFailure.SIZE_MISMATCH, sum)
            return finishFile(outFile, ID, digest, expectedBytes)
        } finally {
            pool.shutdownNow()
            tracker.abortAll()
        }
    }

    private fun finishFile(outFile: File, id: String, digest: String?, expectedBytes: Long?): DownloadResult {
        if (expectedBytes != null && expectedBytes > 0 && outFile.length() != expectedBytes) {
            DownloadFiles.discardPart(outFile)
            return failure(outFile, id, DirectFailure.SIZE_MISMATCH, 0)
        }
        val sha = FileHash.sha256(outFile)
        if (digest != null && sha != digest) {
            DownloadFiles.discardPart(outFile)
            return failure(outFile, id, DirectFailure.SHA256_MISMATCH, 0)
        }
        return DownloadResult(
            true, outFile, outFile.length(), id, null,
            nodesTried = 1, errors = emptyList(), sha256 = sha,
        )
    }

    private fun failure(outFile: File, id: String, code: String, bytes: Long): DownloadResult =
        DownloadResult(
            false, outFile, bytes.coerceAtLeast(0L), id, code,
            nodesTried = 1, errors = emptyList(), resumable = false,
        )

    private fun cancelled(outFile: File, id: String, bytesHint: Long): DownloadResult {
        val kept = DownloadFiles.resumableBytes(outFile)
        return DownloadResult(
            false, outFile, maxOf(bytesHint, kept), id, DirectFailure.CANCELLED,
            cancelled = true, nodesTried = 1, errors = emptyList(), resumable = kept > 0,
        )
    }
}
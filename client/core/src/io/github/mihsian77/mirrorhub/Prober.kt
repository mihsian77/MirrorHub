package io.github.mihsian77.mirrorhub

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.HttpURLConnection
import java.net.URL

data class ProbeResult(
    val id: String,
    val link: String,
    val ok: Boolean,
    val latencyMs: Long?,
    val status: Int?,
    val error: String?,
    /** 512 KB Range 样本的实测吞吐（字节/秒）；只测延迟或吞吐失败时为 null */
    val speedBytesPerSec: Long? = null,
    /** 吞吐样本实际读到的字节数，用来判断样本是否完整 */
    val speedSampleBytes: Long = 0,
    /** 延迟通过但吞吐测试失败时的原因，不把原本可用的节点判死 */
    val speedError: String? = null,
    val at: Long = System.currentTimeMillis(),
)

/**
 * 客户端侧两段测速：先请求 64 字节小样本并逐字比对，确认真能拿到正确内容；
 * 通过后可选再请求一个 512 KB Range 样本，算本机到节点的下载吞吐。
 * 吞吐失败不会把延迟通过的节点判死，只把速度留空。
 * 结果边测边回调，界面不用等全部跑完才更新。
 */
object Prober {

    const val SAMPLE = "https://raw.githubusercontent.com/octocat/Hello-World/master/README"
    const val SPEED_SAMPLE = "https://raw.githubusercontent.com/torvalds/linux/v6.6/MAINTAINERS"
    const val SPEED_BYTES = 512 * 1024
    private const val EXPECT = "Hello World!"

    suspend fun probeAll(
        candidates: List<Candidate>,
        timeoutMs: Int = 3500,
        concurrency: Int = 12,
        measureSpeed: Boolean = true,
        speedBytes: Int = SPEED_BYTES,
        shouldCancel: () -> Boolean = { false },
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        onResult: (ProbeResult) -> Unit = {},
    ): List<ProbeResult> = coroutineScope {
        val gate = Semaphore(concurrency.coerceAtLeast(1))
        val total = candidates.size
        val done = java.util.concurrent.atomic.AtomicInteger()
        candidates
            .map { c ->
                async(Dispatchers.IO) {
                    val result = gate.withPermit {
                        if (shouldCancel()) null else probeOne(c, timeoutMs, measureSpeed, speedBytes, shouldCancel)
                    }
                    if (result != null) {
                        onResult(result)
                        onProgress(done.incrementAndGet(), total)
                    }
                    result
                }
            }
            .awaitAll()
            .filterNotNull()
    }

    private fun probeOne(
        candidate: Candidate,
        timeoutMs: Int,
        measureSpeed: Boolean,
        speedBytes: Int,
        shouldCancel: () -> Boolean,
    ): ProbeResult? {
        val link = try {
            LinkBuilder.build(candidate.url, candidate.urlTemplate, GitHubUrl.parse(SAMPLE))
        } catch (e: Exception) {
            return ProbeResult(candidate.id, "", false, null, null, "build_failed")
        }

        var conn: HttpURLConnection? = null
        val start = System.nanoTime()
        val base = try {
            conn = URL(link).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "MirrorHub-Client")
            val code = conn.responseCode
            val latency = (System.nanoTime() - start) / 1_000_000
            if (code !in 200..299) {
                ProbeResult(candidate.id, link, false, latency, code, "HTTP $code")
            } else {
                // readNBytes 是 Java 9 API，minSdk 26 上没有，手动读满 64 字节
                val body = conn.inputStream.use { input ->
                    val buf = ByteArray(64)
                    var n = 0
                    while (n < buf.size) {
                        val r = input.read(buf, n, buf.size - n)
                        if (r < 0) break
                        n += r
                    }
                    buf.copyOf(n)
                }
                val text = String(body, Charsets.UTF_8).trim()
                if (text == EXPECT) {
                    ProbeResult(candidate.id, link, true, latency, code, null)
                } else {
                    ProbeResult(candidate.id, link, false, latency, code, "content_mismatch")
                }
            }
        } catch (e: Exception) {
            ProbeResult(
                candidate.id, link, false,
                (System.nanoTime() - start) / 1_000_000,
                null, e.javaClass.simpleName,
            )
        } finally {
            conn?.disconnect()
        }

        if (!base.ok || !measureSpeed || shouldCancel() || speedBytes <= 0) return base
        return measureThroughput(candidate, base, timeoutMs, speedBytes, shouldCancel)
    }

    private fun measureThroughput(
        candidate: Candidate,
        base: ProbeResult,
        timeoutMs: Int,
        speedBytes: Int,
        shouldCancel: () -> Boolean,
    ): ProbeResult? {
        val target = GitHubUrl.parse(SPEED_SAMPLE)
        val link = runCatching { LinkBuilder.build(candidate.url, candidate.urlTemplate, target) }
            .getOrNull() ?: return base.copy(speedError = "build_failed")
        var conn: HttpURLConnection? = null
        val startedAt = System.nanoTime()
        return try {
            conn = URL(link).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = maxOf(timeoutMs * 3, 8_000)
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "MirrorHub-Client")
            conn.setRequestProperty("Accept-Encoding", "identity")
            conn.setRequestProperty("Range", "bytes=0-${speedBytes - 1}")
            val code = conn.responseCode
            if (code != 206) {
                return base.copy(speedError = "speed_bad_status")
            }
            val range = Regex("bytes (\\d+)-(\\d+)/(\\d+)")
                .matchEntire(conn.getHeaderField("Content-Range").orEmpty().trim())
                ?: return base.copy(speedError = "bad_content_range")
            val rangeStart = range.groupValues[1].toLongOrNull()
            val rangeEnd = range.groupValues[2].toLongOrNull()
            val total = range.groupValues[3].toLongOrNull()
            if (rangeStart != 0L || rangeEnd != speedBytes - 1L || total == null || total < speedBytes) {
                return base.copy(speedError = "bad_content_range")
            }
            val contentType = conn.contentType.orEmpty().lowercase()
            if ("text/html" in contentType || "application/xhtml" in contentType) {
                return base.copy(speedError = "content_mismatch")
            }
            var read = 0L
            val head = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(32 * 1024)
                while (read < speedBytes) {
                    if (shouldCancel()) return null
                    val want = minOf(buf.size.toLong(), speedBytes - read).toInt()
                    val n = input.read(buf, 0, want)
                    if (n < 0) break
                    if (head.size() < 512) head.write(buf, 0, minOf(n, 512 - head.size()))
                    read += n
                }
            }
            val headText = head.toString("UTF-8").trimStart().lowercase()
            val looksHtml = headText.startsWith("<!doctype") || headText.startsWith("<html") ||
                headText.startsWith("<?xml") || headText.contains("<html") ||
                headText.contains("<head") || headText.contains("<body")
            if (looksHtml) {
                return base.copy(speedError = "content_mismatch")
            }
            val elapsedNs = System.nanoTime() - startedAt
            if (read <= 0L || elapsedNs <= 0L) {
                base.copy(speedError = "speed_sample_empty")
            } else if (read < speedBytes) {
                base.copy(speedSampleBytes = read, speedError = "speed_sample_short")
            } else {
                base.copy(
                    speedBytesPerSec = (read * 1_000_000_000L / elapsedNs).coerceAtLeast(1L),
                    speedSampleBytes = read,
                )
            }
        } catch (e: Exception) {
            base.copy(speedError = e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }
}
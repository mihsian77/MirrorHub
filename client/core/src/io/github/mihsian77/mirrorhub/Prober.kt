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
)

/**
 * 客户端侧轻量测速：只请求 raw 小样本并逐字比对，不跑 MirrorHub 巡检那套完整能力矩阵。
 * 目的是在用户机器上排一遍可用顺序，结果只在本机有效，不回写仓库。
 */
object Prober {

    const val SAMPLE = "https://raw.githubusercontent.com/octocat/Hello-World/master/README"
    private const val EXPECT = "Hello World!"

    suspend fun probeAll(
        candidates: List<Candidate>,
        timeoutMs: Int = 6000,
        concurrency: Int = 8,
    ): List<ProbeResult> = coroutineScope {
        val gate = Semaphore(concurrency.coerceAtLeast(1))
        candidates
            .map { c -> async(Dispatchers.IO) { gate.withPermit { probeOne(c, timeoutMs) } } }
            .awaitAll()
    }

    private fun probeOne(candidate: Candidate, timeoutMs: Int): ProbeResult {
        val link = try {
            LinkBuilder.build(candidate.url, candidate.urlTemplate, GitHubUrl.parse(SAMPLE))
        } catch (e: Exception) {
            return ProbeResult(candidate.id, "", false, null, null, "build_failed")
        }

        var conn: HttpURLConnection? = null
        val start = System.nanoTime()
        return try {
            conn = URL(link).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "MirrorHub-Android/0.1")
            val code = conn.responseCode
            val latency = (System.nanoTime() - start) / 1_000_000
            if (code !in 200..299) {
                ProbeResult(candidate.id, link, false, latency, code, "HTTP $code")
            } else {
                val body = conn.inputStream.use { it.readNBytes(64) }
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
    }
}

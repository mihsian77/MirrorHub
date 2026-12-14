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
 * 结果边测边回调，界面不用等全部跑完才更新。
 */
object Prober {

    const val SAMPLE = "https://raw.githubusercontent.com/octocat/Hello-World/master/README"
    private const val EXPECT = "Hello World!"

    suspend fun probeAll(
        candidates: List<Candidate>,
        timeoutMs: Int = 3500,
        concurrency: Int = 12,
        onResult: (ProbeResult) -> Unit = {},
    ): List<ProbeResult> = coroutineScope {
        val gate = Semaphore(concurrency.coerceAtLeast(1))
        candidates
            .map { c ->
                async(Dispatchers.IO) {
                    val result = gate.withPermit { probeOne(c, timeoutMs) }
                    onResult(result)
                    result
                }
            }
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
    }
}

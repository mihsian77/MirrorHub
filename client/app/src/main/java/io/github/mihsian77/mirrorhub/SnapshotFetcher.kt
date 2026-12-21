package io.github.mihsian77.mirrorhub

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class SnapshotFetchOutcome(
    /** 比 current 新的已验签快照；没抢到就是 null */
    val got: String?,
    /** 与 got 配对的签名原文（Base64 + 换行），缓存时要一起保存 */
    val gotSig: String?,
    /** 是否至少有一个地址返回了通过验签的清单（内容可能和本地一样旧） */
    val sawAny: Boolean,
    /** 是否遇到过验签失败或缺少签名的候选（这些内容已拒绝使用） */
    val rejected: Boolean,
    val elapsedMs: Long,
)

/** 前台手动刷新和后台定时刷新共用：多个节点同时抢新快照，只有验签通过且更新的谁赢。 */
object SnapshotFetcher {
    suspend fun fetch(bootstrap: Bootstrap?, current: String): SnapshotFetchOutcome {
        val stamp = System.currentTimeMillis()
        val urls = PoolRefresh.fetchUrls(bootstrap).map { url ->
            // 带上时间戳，绕开节点和 CDN 上的旧缓存；节点把整条目标地址当路径代理，查询串会一起带过去
            "$url${if ('?' in url) '&' else '?'}x=$stamp"
        }
        val started = System.currentTimeMillis()
        val seen = AtomicReference<String?>(null)
        val rejected = AtomicBoolean(false)
        val got = withContext(Dispatchers.IO) {
            supervisorScope {
                val winner = CompletableDeferred<Pair<String, String>>()
                val jobs = urls.map { url ->
                    launch {
                        val text = runCatching {
                            GitHubApi.getText(url, connectTimeoutMs = 3_000, readTimeoutMs = 4_000)
                        }.getOrNull() ?: return@launch
                        val sig = runCatching {
                            GitHubApi.getText(PoolRefresh.signatureUrl(url), connectTimeoutMs = 3_000, readTimeoutMs = 4_000)
                        }.getOrNull()?.trim()
                        if (!PoolRefresh.verifySnapshot(text, sig)) {
                            rejected.set(true)
                            return@launch
                        }
                        seen.compareAndSet(null, text)
                        if (PoolRefresh.isNewer(text, current)) winner.complete(text to sig!!)
                    }
                }
                val hit = withTimeoutOrNull(7_000) { winner.await() }
                jobs.forEach { it.cancel() }
                hit
            }
        }
        return SnapshotFetchOutcome(
            got = got?.first,
            gotSig = got?.second,
            sawAny = seen.get() != null,
            rejected = rejected.get(),
            elapsedMs = System.currentTimeMillis() - started,
        )
    }
}
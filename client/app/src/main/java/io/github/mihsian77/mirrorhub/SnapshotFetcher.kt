package io.github.mihsian77.mirrorhub

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference

data class SnapshotFetchOutcome(
    /** 比 current 新的可用快照；没抢到就是 null */
    val got: String?,
    /** 是否至少有一个地址返回了内容（内容可能和本地一样旧） */
    val sawAny: Boolean,
    val elapsedMs: Long,
)

/** 前台手动刷新和后台定时刷新共用：多个节点同时抢新快照，谁先给出可用且更新的谁赢。 */
object SnapshotFetcher {
    suspend fun fetch(bootstrap: Bootstrap?, current: String): SnapshotFetchOutcome {
        val stamp = System.currentTimeMillis()
        val urls = PoolRefresh.fetchUrls(bootstrap).map { url ->
            // 带上时间戳，绕开节点和 CDN 上的旧缓存；节点把整条目标地址当路径代理，查询串会一起带过去
            "$url${if ('?' in url) '&' else '?'}x=$stamp"
        }
        val started = System.currentTimeMillis()
        val seen = AtomicReference<String?>(null)
        val got = withContext(Dispatchers.IO) {
            supervisorScope {
                val winner = CompletableDeferred<String>()
                val jobs = urls.map { url ->
                    launch {
                        val text = runCatching {
                            GitHubApi.getText(url, connectTimeoutMs = 3_000, readTimeoutMs = 4_000)
                        }.getOrNull()
                        if (text != null) {
                            seen.compareAndSet(null, text)
                            if (PoolRefresh.isNewer(text, current)) winner.complete(text)
                        }
                    }
                }
                val hit = withTimeoutOrNull(7_000) { winner.await() }
                jobs.forEach { it.cancel() }
                hit
            }
        }
        return SnapshotFetchOutcome(got, seen.get() != null, System.currentTimeMillis() - started)
    }
}
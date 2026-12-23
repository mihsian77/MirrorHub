package io.github.mihsian77.mirrorhub

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 从仓库根目录拉 feedback.json（中继地址配置）。镜像候选并发抢答，超时或全挂返回 null，
 * 调用方继续用安装包内占位配置，不阻塞反馈页。
 */
object FeedbackConfigFetcher {
    private const val CONFIG_URL = "https://raw.githubusercontent.com/mihsian77/MirrorHub/main/feedback.json"

    suspend fun fetch(candidates: List<Candidate>): FeedbackConfig? = withContext(Dispatchers.IO) {
        val target = GitHubUrl.parse(CONFIG_URL)
        val stamp = System.currentTimeMillis()
        val urls = buildList {
            add("$CONFIG_URL?x=$stamp")
            candidates.sortedBy { it.latencyMs ?: Int.MAX_VALUE }.take(10).forEach { c ->
                val built = runCatching { LinkBuilder.build(c.url, c.urlTemplate, target) }.getOrNull()
                if (!built.isNullOrBlank()) add("$built${if ('?' in built) '&' else '?'}x=$stamp")
            }
        }.distinct()
        supervisorScope {
            val winner = CompletableDeferred<FeedbackConfig>()
            val jobs = urls.map { url ->
                launch {
                    val text = runCatching {
                        GitHubApi.getText(url, connectTimeoutMs = 2_500, readTimeoutMs = 3_500)
                    }.getOrNull() ?: return@launch
                    val cfg = Feedback.parseConfig(text) ?: return@launch
                    winner.complete(cfg)
                }
            }
            val hit = withTimeoutOrNull(4_000) { winner.await() }
            jobs.forEach { it.cancel() }
            hit
        }
    }
}
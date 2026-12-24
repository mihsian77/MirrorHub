package io.github.mihsian77.mirrorhub

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 从仓库根目录拉 feedback.json（中继地址配置）及其 Ed25519 签名。
 * 同一来源的配置与签名必须配对成功且验签通过才采用；镜像候选并发抢答，超时或失败返回 null，
 * 调用方继续用安装包内占位配置，不阻塞反馈页。
 */
object FeedbackConfigFetcher {
    suspend fun fetch(candidates: List<Candidate>): FeedbackConfig? = withContext(Dispatchers.IO) {
        val sources = Feedback.configSources(candidates, System.currentTimeMillis())
        supervisorScope {
            val winner = CompletableDeferred<FeedbackConfig>()
            val jobs = sources.map { source ->
                launch {
                    val configJob = async {
                        runCatching {
                            GitHubApi.getText(source.configUrl, connectTimeoutMs = 2_500, readTimeoutMs = 3_500)
                        }.getOrNull()
                    }
                    val sigJob = async {
                        runCatching {
                            GitHubApi.getText(source.sigUrl, connectTimeoutMs = 2_500, readTimeoutMs = 3_500)
                        }.getOrNull()
                    }
                    val text = configJob.await() ?: return@launch
                    val signature = sigJob.await() ?: return@launch
                    if (!Feedback.verifyConfigSignature(text, signature)) return@launch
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
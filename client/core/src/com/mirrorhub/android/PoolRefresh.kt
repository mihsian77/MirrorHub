package com.mirrorhub.android

import java.time.Instant

/**
 * 节点池快照的刷新策略。
 *
 * bootstrap.json 里那批节点只负责把 mirrors.json 代理出来，直连地址留作最后兜底；
 * 快照新旧看文件自带的 updated_at，不看文件里藏了多久。
 */
object PoolRefresh {

    const val DEFAULT_FETCH_PATH = "https://mirrorhub-feedback.netlify.app/v1/data/mirrors.json"

    /** 超过这个小时数才去拉，避免每次启动都打一遍节点 */
    const val TTL_HOURS = 12

    /** 代理节点最多试几个，试完再直连 */
    const val MAX_FETCH_NODES = 4

    fun updatedAt(text: String): Instant? =
        runCatching { json.decodeFromString<Mirrors>(text).updatedAt }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Instant.parse(it) }.getOrNull() }

    /** 缺 updated_at 或解析不了按过期处理，宁可多拉一次 */
    fun isStale(updatedAt: Instant?, now: Instant, ttlHours: Int = TTL_HOURS): Boolean =
        updatedAt == null || now.isAfter(updatedAt.plusSeconds(ttlHours * 3600L))

    /** 能用的快照：能解析出节点 */
    fun isUsable(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val mirrors = runCatching { json.decodeFromString<Mirrors>(text) }.getOrNull() ?: return false
        return mirrors.nodes.isNotEmpty()
    }

    /** 节点清单必须带合法签名，缺少或验签失败都不采用 */
    fun verifySnapshot(text: String?, signature: String?): Boolean {
        if (text.isNullOrBlank() || signature.isNullOrBlank()) return false
        return NodeSignature.verify(text, signature)
    }

    /** 清单地址换成同目录的分离签名地址（mirrors.json -> mirrors.sig），保留查询串 */
    fun signatureUrl(dataUrl: String): String {
        val queryAt = dataUrl.indexOf('?')
        val base = if (queryAt >= 0) dataUrl.substring(0, queryAt) else dataUrl
        val query = if (queryAt >= 0) dataUrl.substring(queryAt) else ""
        val slash = base.lastIndexOf('/')
        if (slash < 0) return dataUrl
        val segment = base.substring(slash + 1)
        val dot = segment.lastIndexOf('.')
        val sigSegment = if (dot > 0) segment.substring(0, dot) + ".sig" else "$segment.sig"
        return base.substring(0, slash + 1) + sigSegment + query
    }

    /** 拉回来的比手上的旧就不换，防止节点回了份历史文件把新数据盖掉 */
    fun isNewer(candidate: String, current: String?): Boolean {
        if (!isUsable(candidate)) return false
        if (current.isNullOrBlank()) return true
        val c = updatedAt(candidate) ?: return false
        val cur = updatedAt(current) ?: return true
        return c.isAfter(cur)
    }

    /** 缓存与内置快照谁新用谁，缓存坏了退回内置 */
    fun pickSnapshot(cached: String?, asset: String): String {
        val cache = cached ?: return asset
        if (!isUsable(cache)) return asset
        val c = updatedAt(cache) ?: return asset
        val a = updatedAt(asset) ?: return cache
        return if (c.isBefore(a)) asset else cache
    }

    /**
     * 抓取地址。目标本身是 GitHub 域名时才走通用代理；中性服务入口直连即可，
     * 避免把 Netlify 地址拼到只认 GitHub URL 的代理模板后面白白等超时。
     */
    fun fetchUrls(bootstrap: Bootstrap?, defaultTarget: String = DEFAULT_FETCH_PATH): List<String> {
        val target = bootstrap?.fetchPath?.takeIf { it.isNotBlank() } ?: defaultTarget
        val host = runCatching { java.net.URI(target).host.orEmpty().lowercase() }.getOrDefault("")
        if (host != "github.com" && !host.endsWith(".githubusercontent.com")) {
            return listOf(target)
        }
        val proxied = BootstrapLoader.probeOrder(bootstrap?.nodes ?: emptyList())
            .asSequence()
            .map { it.url.trim() }
            .filter { it.isNotEmpty() }
            .map { "${it.trimEnd('/')}/$target" }
            .take(MAX_FETCH_NODES)
            .toList()
        return (proxied + target).distinct()
    }
}

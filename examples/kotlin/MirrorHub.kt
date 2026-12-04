// MirrorHub Kotlin 接入示例（mirrors.json 能力矩阵版）
// 用法：复制 MirrorHub.kt 到项目中
//   1. 调用 MirrorHub.refresh() 拉取节点
//   2. 调用 MirrorHub.getAttribution() 获取来源声明，在设置页 UI 中显示
//   3. 调用 MirrorHub.getFastestDownloadUrl() 获取加速后的下载 URL
//
// ⚠️ 使用条款：必须在 UI 中显示 MirrorHub 来源声明（见 getAttribution()）
//
// 为什么拉 mirrors.json 而不是 active-nodes.json：
//   active-nodes 只有通用前缀代理，URL 形态统一；
//   mirrors 带 capabilities 和每个节点自己的 url_template，能覆盖 CDN 直连（jsDelivr 这类）。
package com.example.mirrorhub

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URL

@Serializable
data class MirrorNode(
    val id: String,
    val url: String,
    val domain: String = "",
    val category: String = "",
    @SerialName("latency_ms") val latencyMs: Long? = null,
    val capabilities: List<String> = emptyList(),
    @SerialName("url_template") val urlTemplate: String? = null
)

@Serializable
data class MirrorsResponse(
    val source: String = "",
    @SerialName("source_url") val sourceUrl: String = "",
    val license: String = "",
    @SerialName("attribution_required") val attributionRequired: Boolean = false,
    @SerialName("attribution_text") val attributionText: String = "节点由 MirrorHub 提供",
    @SerialName("attribution_url") val attributionUrl: String = "https://github.com/mihsian77/MirrorHub",
    @SerialName("updated_at") val updatedAt: String = "",
    val contract: Map<String, String> = emptyMap(),
    val nodes: List<MirrorNode> = emptyList()
)

/** 来源声明数据类，用于在 UI 中显示 */
data class Attribution(
    val required: Boolean,
    val text: String,
    val url: String
)

/** 从 GitHub 原始地址里解析出的字段，模板占位符要用到 */
private data class GithubRef(
    val kind: String,
    val owner: String,
    val repo: String,
    val tag: String = "",
    val file: String = "",
    val refName: String = "",
    val path: String = ""
)

object MirrorHub {
    private const val MIRRORS_URL =
        "https://raw.githubusercontent.com/mihsian77/MirrorHub/main/mirrors.json"

    private var cache: MirrorsResponse? = null
    private var lastFetch = 0L
    private const val CACHE_TTL = 6 * 3600_000L // 6小时

    private val json = Json { ignoreUnknownKeys = true }

    private val RELEASE = Regex("^https?://github\\.com/([^/]+)/([^/]+)/releases/download/([^/]+)/(.+)$")
    private val RAW = Regex("^https?://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/([^/]+)/(.+)$")
    private val BLOB = Regex("^https?://github\\.com/([^/]+)/([^/]+)/blob/([^/]+)/(.+)$")
    private val REPO = Regex("^https?://github\\.com/([^/]+)/([^/]+?)(?:\\.git)?$")

    /**
     * 拉取节点列表。建议在 App 启动或进入设置页时调用。
     */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() - lastFetch < CACHE_TTL && cache != null) return@withContext true
        runCatching {
            val text = URL(MIRRORS_URL).openStream().use { it.readBytes().decodeToString() }
            cache = json.decodeFromString(MirrorsResponse.serializer(), text)
            lastFetch = System.currentTimeMillis()
            true
        }.getOrDefault(false)
    }

    /** 来源声明，是否必须在 UI 中展示由 required 决定 */
    fun getAttribution(): Attribution {
        val c = cache
        return Attribution(
            required = c?.attributionRequired ?: true,
            text = c?.attributionText ?: "节点由 MirrorHub 提供",
            url = c?.attributionUrl ?: "https://github.com/mihsian77/MirrorHub"
        )
    }

    /**
     * 拿到某个 GitHub 原始地址的加速 URL。
     *
     * 节点按 capabilities 过滤（能力是巡检实测的，不是节点自报），再按延迟升序尝试；
     * 每个节点优先用它自己的 url_template——CDN 直连类节点套通用模板会 404。
     *
     * @param capability 可显式指定 raw/release/clone/api，默认按地址形态推断
     * @return 加速 URL，无可用节点返回 null（调用方回退直连）
     */
    fun getFastestDownloadUrl(githubUrl: String, capability: String? = null): String? {
        val ref = parse(githubUrl) ?: return null
        val cap = capability ?: ref.kind
        val nodes = (cache?.nodes ?: return null)
            .filter { cap in it.capabilities }
            .sortedBy { it.latencyMs ?: Long.MAX_VALUE }
        return nodes.firstNotNullOfOrNull { buildUrl(it, ref, cap, githubUrl) }
    }

    /** 获取所有节点（用于手动选择界面） */
    fun getAllNodes(): List<MirrorNode> = cache?.nodes ?: emptyList()

    private fun parse(raw: String): GithubRef? {
        RELEASE.find(raw)?.let { m ->
            return GithubRef("release", m.groupValues[1], m.groupValues[2],
                tag = m.groupValues[3], file = m.groupValues[4])
        }
        RAW.find(raw)?.let { m ->
            return GithubRef("raw", m.groupValues[1], m.groupValues[2],
                refName = m.groupValues[3], path = m.groupValues[4])
        }
        BLOB.find(raw)?.let { m ->
            return GithubRef("raw", m.groupValues[1], m.groupValues[2],
                refName = m.groupValues[3], path = m.groupValues[4])
        }
        REPO.find(raw)?.let { m ->
            return GithubRef("clone", m.groupValues[1], m.groupValues[2])
        }
        return null
    }

    private fun buildUrl(node: MirrorNode, ref: GithubRef, cap: String, originalUrl: String): String? {
        val own = node.urlTemplate?.takeIf { supports(it, cap) }
        val template = own ?: cache?.contract?.get(cap)?.takeIf { supports(it, cap) } ?: return null

        val full = if (node.url.startsWith("http")) node.url else "https://${node.url}"
        // 模板自己写了协议（https://{node_url}/...）时只填域名，否则填完整 url
        val nodeUrl = if (template.startsWith("https://{node_url") || template.startsWith("http://{node_url"))
            full.substringAfter("://").trimEnd('/') else {
            full.trimEnd('/')
        }

        val values = mapOf(
            "node" to full,
            "node_url" to nodeUrl,
            "github_url" to githubUrl(ref, originalUrl),
            "owner" to ref.owner,
            "repo" to ref.repo,
            "tag" to ref.tag,
            "file" to ref.file,
            "ref" to ref.refName,
            "path" to ref.path
        )
        var out = template
        for ((k, v) in values) out = out.replace("{$k}", v)
        return out.takeIf { !it.contains("{") }
    }

    private fun supports(template: String, cap: String): Boolean =
        template.contains("{github_url}") || (cap == "raw" && template.contains("{path}"))

    private fun githubUrl(ref: GithubRef, original: String): String {
        if (ref.kind == "raw" && original.contains("github.com/") && original.contains("/blob/")) {
            return "https://raw.githubusercontent.com/${ref.owner}/${ref.repo}/${ref.refName}/${ref.path}"
        }
        return original
    }
}

// 使用示例：
//
// // 1. App 启动时拉取节点
// lifecycleScope.launch { MirrorHub.refresh() }
//
// // 2. 设置页显示来源声明（必须）
// val attr = MirrorHub.getAttribution()
// if (attr.required) {
//     Text("${attr.text} ↗", modifier = Modifier.clickable { openUrl(attr.url) })
// }
//
// // 3. 下载时获取加速 URL，节点失败由调用方换下一个或回退直连
// val url = MirrorHub.getFastestDownloadUrl("https://github.com/cli/cli/releases/download/v2.0.0/x.txt") ?: original

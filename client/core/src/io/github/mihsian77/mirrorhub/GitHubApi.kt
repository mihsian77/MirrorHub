package io.github.mihsian77.mirrorhub

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 查 GitHub 接口，给收藏和浏览用。
 *
 * 请求先打到支持 api 的节点（`{node}/https://api.github.com/...`），节点全挂再直连兜底。
 * 直连受出口 IP 60 次/小时限制，国内网络还常不通，所以节点排前面。
 */
object GitHubApi {
    const val API = "https://api.github.com"

    /** 一个能代理 API 的节点。 */
    data class ApiEndpoint(val id: String, val base: String)

    data class RepoItem(
        val fullName: String,
        val createdAt: String?,
        val pushedAt: String?,
        val description: String?,
        val isFork: Boolean = false,
        val stars: Int = 0,
    )

    /** Release 里的一个可下载文件。 */
    data class ReleaseAsset(
        val name: String,
        val size: Long,
        val downloadUrl: String,
    )

    /** 一个 Release：tag、发布时间、说明和它挂的文件。 */
    data class ReleaseItem(
        val tagName: String,
        val publishedAt: String?,
        val prerelease: Boolean,
        val notes: String?,
        val assets: List<ReleaseAsset>,
    )

    /** 项目基本信息，仓库页顶部用。 */
    data class RepoInfo(
        val fullName: String,
        val description: String?,
        val stars: Int,
        val pushedAt: String?,
    )

    /** 一个版本行：Release 的带资产，只有 tag 的带源码包地址。 */
    data class VersionEntry(
        val tag: String,
        val fromRelease: Boolean,
        val publishedAt: String?,
        val prerelease: Boolean,
        val notes: String?,
        val assets: List<ReleaseAsset>,
        val sourceZip: String,
        val sourceTar: String,
    )

    /** 从 mirrors.json 里挑出 capabilities 含 api 的节点，按延迟从快到慢。 */
    fun apiEndpoints(mirrors: Mirrors?): List<ApiEndpoint> {
        if (mirrors == null) return emptyList()
        return mirrors.nodes
            .filter { it.capabilities.contains("api") }
            .sortedBy { it.latencyMs ?: Int.MAX_VALUE }
            .mapNotNull { node ->
                val raw = node.url.ifBlank { node.domain }
                if (raw.isBlank()) return@mapNotNull null
                val base = if (raw.startsWith("http")) raw.trimEnd('/') else "https://${raw.trimEnd('/')}"
                ApiEndpoint(node.id, base)
            }
    }

    /** 从 mirrors.json 原文里拿节点，解析失败就当没有。 */
    fun endpointsFromMirrorsJson(text: String): List<ApiEndpoint> {
        val mirrors = runCatching { json.decodeFromString<Mirrors>(text) }.getOrNull()
        return apiEndpoints(mirrors)
    }

    /** mirrors.json 原文折成下载用的候选节点，解析失败就当没有。 */
    fun candidatesFromMirrorsJson(text: String): List<Candidate> {
        val mirrors = runCatching { json.decodeFromString<Mirrors>(text) }.getOrNull() ?: return emptyList()
        return mirrors.toCandidates()
    }

    private fun getRaw(url: String, token: String?): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "MirrorHub-Client")
            if (!token.isNullOrBlank()) {
                conn.setRequestProperty("Authorization", "Bearer $token")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun body(url: String, token: String?): JsonElement? {
        val text = getRaw(url, token) ?: return null
        val el = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return null
        // 节点出错时可能回一段 200 的 HTML 或 {"message": ...}，别当数据用
        if (el is JsonObject && el["message"] != null) return null
        return el
    }

    /** 按节点顺序试，最后直连。path 不带前导斜杠，例如 `users/foo/repos`。 */
    fun fetch(path: String, endpoints: List<ApiEndpoint>, token: String? = null): JsonElement? {
        val p = path.trimStart('/')
        for (e in endpoints) {
            body("${e.base}/https://api.github.com/$p", token)?.let { return it }
        }
        return body("$API/$p", token)
    }

    /** 作者名下的仓库，按最近 push 排序；fork 自行看 isFork。 */
    fun ownerRepos(
        owner: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 30,
    ): List<RepoItem> {
        val el = fetch("users/${enc(owner)}/repos?type=owner&sort=pushed&direction=desc&per_page=$perPage", endpoints, token)
            ?: return emptyList()
        val arr = runCatching { el.jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull repo@{ item ->
            val o = item.jsonObject
            val name = o["full_name"]?.jsonPrimitive?.contentOrNull ?: return@repo null
            return@repo RepoItem(
                fullName = name,
                createdAt = o["created_at"]?.jsonPrimitive?.contentOrNull,
                pushedAt = o["pushed_at"]?.jsonPrimitive?.contentOrNull,
                description = o["description"]?.jsonPrimitive?.contentOrNull,
                isFork = o["fork"]?.jsonPrimitive?.booleanOrNull ?: false,
                stars = o["stargazers_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
            )
        }
    }

    /** 解析 /releases 的返回，抽出来是为了能单测。 */
    fun parseReleases(el: JsonElement): List<ReleaseItem> {
        val arr = runCatching { el.jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull rel@{ item ->
            val o = runCatching { item.jsonObject }.getOrNull() ?: return@rel null
            val tag = o["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@rel null
            val assets = runCatching { o["assets"]?.jsonArray }.getOrNull()?.mapNotNull asset@{ a ->
                val ao = runCatching { a.jsonObject }.getOrNull() ?: return@asset null
                val name = ao["name"]?.jsonPrimitive?.contentOrNull ?: return@asset null
                val url = ao["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@asset null
                ReleaseAsset(name, ao["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L, url)
            } ?: emptyList()
            ReleaseItem(
                tagName = tag,
                publishedAt = o["published_at"]?.jsonPrimitive?.contentOrNull,
                prerelease = o["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false,
                notes = o["body"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                assets = assets,
            )
        }
    }

    /** 解析单个仓库信息。 */
    fun parseRepoInfo(el: JsonElement, fallbackName: String): RepoInfo? {
        val o = runCatching { el.jsonObject }.getOrNull() ?: return null
        return RepoInfo(
            fullName = o["full_name"]?.jsonPrimitive?.contentOrNull ?: fallbackName,
            description = o["description"]?.jsonPrimitive?.contentOrNull,
            stars = o["stargazers_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
            pushedAt = o["pushed_at"]?.jsonPrimitive?.contentOrNull,
        )
    }

    /** 仓库基本信息。 */
    fun repoInfo(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
    ): RepoInfo? {
        val el = fetch("repos/${enc(owner)}/${enc(repo)}", endpoints, token) ?: return null
        return parseRepoInfo(el, "$owner/$repo")
    }

    /** tag 的源码包地址，Release 没挂文件时的兜底下载。 */
    fun sourceZip(owner: String, repo: String, tag: String): String =
        "https://github.com/$owner/$repo/archive/refs/tags/$tag.zip"

    fun sourceTar(owner: String, repo: String, tag: String): String =
        "https://github.com/$owner/$repo/archive/refs/tags/$tag.tar.gz"

    /**
     * 把 Release 和 tag 合成一张版本表。
     * Release 在前（带说明和文件），只有 tag 的排后面（只能下源码包），
     * 两边有重复 tag 时以 Release 为准，不重复出两行。
     */
    fun versionEntries(
        owner: String,
        repo: String,
        releases: List<ReleaseItem>,
        tags: List<String>,
    ): List<VersionEntry> {
        val seen = LinkedHashSet<String>()
        val out = mutableListOf<VersionEntry>()
        for (r in releases) {
            if (!seen.add(r.tagName)) continue
            out += VersionEntry(
                tag = r.tagName,
                fromRelease = true,
                publishedAt = r.publishedAt,
                prerelease = r.prerelease,
                notes = r.notes,
                assets = r.assets,
                sourceZip = sourceZip(owner, repo, r.tagName),
                sourceTar = sourceTar(owner, repo, r.tagName),
            )
        }
        for (t in tags) {
            if (!seen.add(t)) continue
            out += VersionEntry(
                tag = t,
                fromRelease = false,
                publishedAt = null,
                prerelease = false,
                notes = null,
                assets = emptyList(),
                sourceZip = sourceZip(owner, repo, t),
                sourceTar = sourceTar(owner, repo, t),
            )
        }
        return out
    }

    /** 解析 /tags 的返回，只留名字。 */
    fun parseTagNames(el: JsonElement): List<String> {
        val arr = runCatching { el.jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { runCatching { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
    }

    /** 项目的 Release 列表，最新的在前。 */
    fun releases(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 100,
    ): List<ReleaseItem> {
        val el = fetch("repos/${enc(owner)}/${enc(repo)}/releases?per_page=$perPage", endpoints, token)
            ?: return emptyList()
        return parseReleases(el)
    }

    /** 项目的 tag 名列表，最新的在前。 */
    fun tags(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 100,
    ): List<String> {
        val el = fetch("repos/${enc(owner)}/${enc(repo)}/tags?per_page=$perPage", endpoints, token)
            ?: return emptyList()
        return parseTagNames(el)
    }

    /** 项目最新的 tag 名，没有 tag 或请求全失败返回 null。 */
    fun latestTag(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
    ): String? = tags(owner, repo, endpoints, token, perPage = 10).firstOrNull()

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

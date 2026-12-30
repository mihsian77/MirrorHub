package com.mirrorhub.android

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.time.Instant
import java.net.URL
import java.net.URLEncoder

/**
 * 查 GitHub 接口，给收藏和浏览用。
 *
 * 不填 token 时先走支持 api 的镜像节点，全挂再直连兜底。
 * 填了 token 只直连 api.github.com：Authorization 里的凭据不能交给第三方节点。
 */
object GitHubApi {
    const val API = "https://api.github.com"

    /** 一次接口请求最多试几个代理节点，全挂就别硬等，走直连 */
    const val MAX_ENDPOINT_TRIES = 6

    /** 版本表最多翻几页，每页 100 条；再多就别在手机上滚了 */
    const val MAX_VERSION_PAGES = 5

    /** 作者仓库列表最多翻 3 页（300 个），再多也不是靠手机翻的 */
    const val MAX_AUTHOR_PAGES = 3

    /** 一个能代理 API 的节点。 */
    data class ApiEndpoint(val id: String, val base: String)

    data class RepoItem(
        val fullName: String,
        val createdAt: String?,
        val pushedAt: String?,
        val description: String?,
        val isFork: Boolean = false,
        val stars: Int = 0,
        /** 主页语言，GitHub 叫 language，没识别出来就是 null */
        val language: String? = null,
        val topics: List<String> = emptyList(),
        val forks: Int = 0,
        val openIssues: Int = 0,
        val license: String? = null,
        val archived: Boolean = false,
        val isPrivate: Boolean = false,
        val visibility: String? = null,
        val homepage: String? = null,
        val defaultBranch: String? = null,
        val updatedAt: String? = null,
        val sizeKb: Int = 0,
    ) {
        /** 当前版本只展示公开仓库；private=true 或 visibility 非 public 都算私有/内部仓库。 */
        val isPublic: Boolean
            get() = !isPrivate && (visibility.isNullOrBlank() || visibility.equals("public", ignoreCase = true))
    }

    /** Release 里的一个可下载文件。 */
    data class ReleaseAsset(
        val name: String,
        val size: Long,
        val downloadUrl: String,
        /** GitHub 发布的摘要，形如 sha256:<64位十六进制>；老接口或未提供时为空 */
        val digest: String? = null,
    )

    /** /tags 返回的一项：tag 名和指向的 commit sha（用于批量补日期）。 */
    data class TagRef(val name: String, val sha: String? = null)

    /** /commits 返回的一项：commit sha 和提交时间。 */
    data class CommitMeta(val sha: String, val date: String)

    /** 一个 Release：tag、发布时间、说明和它挂的文件。 */
    data class ReleaseItem(
        val tagName: String,
        val publishedAt: String?,
        val prerelease: Boolean,
        val notes: String?,
        val assets: List<ReleaseAsset>,
        val htmlUrl: String? = null,
    )

    /** 一页一页取回来的结果；truncated 表示后面可能还有没取到的 */
    data class Paged<T>(val items: List<T>, val truncated: Boolean, val page: Int = 1)

    /**
     * 从指定页开始的一批结果。nextPage 是下一批要请求的页号；
     * failed 表示这批中途请求失败，调用方保留已有条目并允许重试当前页。
     */
    data class PageBatch<T>(
        val items: List<T>,
        val nextPage: Int,
        val hasMore: Boolean,
        val failed: Boolean = false,
    )

    /** 公开的作者资料，只取页面展示需要的字段，不抓邮箱、公司、位置这些。 */
    data class UserProfile(
        val login: String,
        val name: String? = null,
        val avatarUrl: String? = null,
        val bio: String? = null,
        val htmlUrl: String? = null,
        /** GitHub 的 type 字段：个人账号为 User，组织为 Organization。 */
        val isOrganization: Boolean = false,
    )

    /** 项目基本信息，仓库页顶部用。 */
    data class RepoInfo(
        val fullName: String,
        val description: String?,
        val stars: Int,
        val pushedAt: String?,
        val language: String? = null,
        val license: String? = null,
        val forks: Int = 0,
        val isFork: Boolean = false,
        val defaultBranch: String? = null,
        val topics: List<String> = emptyList(),
        val archived: Boolean = false,
        val isPrivate: Boolean = false,
        val visibility: String? = null,
        val homepage: String? = null,
        val updatedAt: String? = null,
        val openIssues: Int = 0,
        /** fork 仓库的上游全名，例如 owner/repo；不是 fork 或接口没给时为 null */
        val parentFullName: String? = null,
    ) {
        val isPublic: Boolean
            get() = !isPrivate && (visibility.isNullOrBlank() || visibility.equals("public", ignoreCase = true))
    }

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
        val releaseUrl: String? = null,
    )

    /** Token 在线校验结果：只用于设置页展示登录名和当前额度，不落盘。 */
    data class TokenCheck(
        val ok: Boolean,
        val login: String? = null,
        val limit: Int? = null,
        val remaining: Int? = null,
        val message: String? = null,
        val unauthorized: Boolean = false,
    )

    /** 带 token 的 API 调用结果：保留 HTTP 状态码，用来区分 401、无权限和网络错误。 */
    data class AuthApiResult<T>(
        val code: Int,
        val value: T? = null,
    ) {
        val ok: Boolean get() = code in 200..299
        val unauthorized: Boolean get() = code == 401
    }

    /** 应用内更新检查用的最新 Release 摘要。 */
    data class AppUpdate(
        val tagName: String,
        val version: String,
        val notes: String?,
        val assetName: String,
        val assetSize: Long,
        val downloadUrl: String,
        val digest: String?,
        val htmlUrl: String?,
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

    /** 一次请求的结果：code 0 表示连不上，此时 text 为空 */
    private class Raw(
        val code: Int,
        val text: String?,
        val limit: Int? = null,
        val remaining: Int? = null,
    )

    private fun getRaw(
        url: String,
        token: String?,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000,
    ): Raw {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "MirrorHub-Client")
            if (!token.isNullOrBlank()) {
                conn.setRequestProperty("Authorization", "Bearer $token")
            }
            val code = conn.responseCode
            val limit = conn.getHeaderField("X-RateLimit-Limit")?.toIntOrNull()
            val remaining = conn.getHeaderField("X-RateLimit-Remaining")?.toIntOrNull()
            if (code !in 200..299) return Raw(code, null, limit, remaining)
            Raw(code, conn.inputStream.use { HttpLimits.readText(it, HttpLimits.MAX_API_BYTES) }, limit, remaining)
        } catch (e: HttpLimits.TooLargeException) {
            Raw(413, null)
        } catch (e: Exception) {
            Raw(0, null)
        } finally {
            conn.disconnect()
        }
    }

    /** 原样取一段文本，用来拉节点池这类非 JSON 接口的地址 */
    fun getText(
        url: String,
        token: String? = null,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000,
    ): String? = getRaw(url, token, connectTimeoutMs, readTimeoutMs).text

    /**
     * 200 里塞了 `message` 是节点自己报的错（限流、仓库不存在之类），换下一个未必更好；
     * 4xx 说明地址本身有问题，重试同一条路径没意义。
     */
    /** 只有连不上和 5xx 才让接口节点冷却；403/429 限流或 2xx 里带 message 不代表节点坏了。 */
    fun shouldCoolEndpoint(code: Int): Boolean = code == 0 || code >= 500

    private fun body(url: String, token: String?): Pair<JsonElement?, Boolean> {
        val raw = getRaw(url, token)
        if (raw.text == null) return null to shouldCoolEndpoint(raw.code)
        val el = runCatching { json.parseToJsonElement(raw.text) }.getOrNull()
        // 2xx 里带 message 多半是上游限流/仓库错误，换下一个节点可以试，但别把这个节点判死
        if (el is JsonObject && el["message"] != null) return null to false
        return el to false
    }

    /**
     * 连不上的节点先冷却一会儿，不再每次请求都撞一遍。
     * 冷却到期自动放回来，节点短暂抖动不至于整个进程都判死。
     */
    private val deadUntil: MutableMap<String, Long> = java.util.Collections.synchronizedMap(mutableMapOf())

    private const val DEAD_COOLDOWN_MS = 3 * 60 * 1000L

    private fun cooling(base: String): Boolean {
        val until = deadUntil[base] ?: return false
        if (System.currentTimeMillis() >= until) {
            deadUntil.remove(base)
            return false
        }
        return true
    }

    /** 本次要试的节点：跳过冷却中的，最多 MAX_ENDPOINT_TRIES 个 */
    fun liveEndpoints(
        endpoints: List<ApiEndpoint>,
        dead: Set<String> = emptySet(),
        limit: Int = MAX_ENDPOINT_TRIES,
    ): List<ApiEndpoint> = endpoints.filterNot { it.base in dead || cooling(it.base) }.take(limit)

    /**
     * 有 token 时不走第三方节点：节点会看到 Authorization 头，凭据只能发给 GitHub 自己。
     * 直接返回空列表，让 fetch 只请求 api.github.com。
     */
    fun endpointsFor(token: String?, endpoints: List<ApiEndpoint>): List<ApiEndpoint> =
        if (token.isNullOrBlank()) endpoints else emptyList()

    /**
     * 无 token 时按节点顺序试，最后直连；有 token 时只直连。
     * path 不带前导斜杠，例如 `users/foo/repos`。
     * 连不上或 5xx 的节点记下来，本次运行内不再重试；返回了 404 之类的说明节点本身是通的。
     */
    fun fetch(path: String, endpoints: List<ApiEndpoint>, token: String? = null): JsonElement? {
        val p = path.trimStart('/')
        for (e in liveEndpoints(endpointsFor(token, endpoints))) {
            val (el, failed) = body("${e.base}/https://api.github.com/$p", token)
            if (failed) {
                deadUntil[e.base] = System.currentTimeMillis() + DEAD_COOLDOWN_MS
            } else {
                deadUntil.remove(e.base)
            }
            if (el != null) return el
        }
        return body("$API/$p", token).first
    }

    /** 作者名下的仓库，按最近 push 排序；fork 自行看 isFork。 */
    fun ownerRepos(
        owner: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 100,
        maxPages: Int = MAX_AUTHOR_PAGES,
    ): List<RepoItem> = ownerReposPaged(owner, endpoints, token, perPage, maxPages)?.items ?: emptyList()

    /** 同 ownerRepos，但要区分「接口全失败」和「作者真没仓库」，并带上是否翻到上限 */
    fun ownerReposPaged(
        owner: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 100,
        maxPages: Int = MAX_AUTHOR_PAGES,
    ): Paged<RepoItem>? {
        var firstFailed = false
        val paged = collectPages(maxPages, perPage) { page ->
            fetch(
                "users/${enc(owner)}/repos?type=owner&sort=pushed&direction=desc&per_page=$perPage&page=$page",
                endpoints, token,
            )?.let { el ->
                runCatching { el.jsonArray }.getOrNull()?.mapNotNull { parseRepoItem(it) }
            } ?: run {
                if (page == 1) firstFailed = true
                null
            }
        }
        if (firstFailed) return null
        return paged.copy(items = RepoAccessPolicy.filterAllowed(paged.items) { it.fullName })
    }

    /** 从 startPage 开始拉一批作者仓库，供「加载更多」按需续翻，不设全局总条数上限。 */
    fun ownerReposBatch(
        owner: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        startPage: Int = 1,
        maxPages: Int = MAX_AUTHOR_PAGES,
        perPage: Int = 100,
    ): PageBatch<RepoItem> = collectAllowedPageBatch(
        startPage = startPage,
        maxPages = maxPages,
        perPage = perPage,
        load = { page ->
            fetch(
                "users/${enc(owner)}/repos?type=owner&sort=pushed&direction=desc&per_page=$perPage&page=$page",
                endpoints, token,
            )?.let { el -> runCatching { el.jsonArray.mapNotNull { parseRepoItem(it) } }.getOrNull() }
        },
        allowed = { RepoAccessPolicy.isAllowedFullName(it.fullName) },
    )

    /** 解析一个仓库条目，字段对齐 GitHub /users/{owner}/repos 的返回，抽出来便于单测。 */
    fun parseRepoItem(item: JsonElement): RepoItem? {
        val o = runCatching { item.jsonObject }.getOrNull() ?: return null
        val name = o["full_name"]?.jsonPrimitive?.contentOrNull ?: return null
        return RepoItem(
                fullName = name,
                createdAt = o["created_at"]?.jsonPrimitive?.contentOrNull,
                pushedAt = o["pushed_at"]?.jsonPrimitive?.contentOrNull,
                description = o["description"]?.jsonPrimitive?.contentOrNull,
                isFork = o["fork"]?.jsonPrimitive?.booleanOrNull ?: false,
                stars = o["stargazers_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                language = o["language"]?.jsonPrimitive?.contentOrNull,
                topics = runCatching {
                    o["topics"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
                }.getOrNull() ?: emptyList(),
                forks = o["forks_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                openIssues = o["open_issues_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                license = runCatching {
                    o["license"]?.jsonObject?.get("spdx_id")?.jsonPrimitive?.contentOrNull
                }.getOrNull()?.takeIf { it != "NOASSERTION" },
                archived = o["archived"]?.jsonPrimitive?.booleanOrNull ?: false,
                isPrivate = o["private"]?.jsonPrimitive?.booleanOrNull ?: false,
                visibility = o["visibility"]?.jsonPrimitive?.contentOrNull,
                homepage = o["homepage"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                defaultBranch = o["default_branch"]?.jsonPrimitive?.contentOrNull,
                updatedAt = o["updated_at"]?.jsonPrimitive?.contentOrNull,
            sizeKb = o["size"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
        )
    }

    /** 解析 /releases 的返回，抽出来是为了能单测。 */
    fun parseReleases(el: JsonElement): List<ReleaseItem> {
        val arr = runCatching { el.jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull rel@{ item ->
            val o = runCatching { item.jsonObject }.getOrNull() ?: return@rel null
            // 草稿对外不可见，带 token 浏览自己的仓库时才拿得到，别当正式版列出来
            if (o["draft"]?.jsonPrimitive?.booleanOrNull == true) return@rel null
            val tag = o["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@rel null
            val assets = runCatching { o["assets"]?.jsonArray }.getOrNull()?.mapNotNull asset@{ a ->
                val ao = runCatching { a.jsonObject }.getOrNull() ?: return@asset null
                val name = ao["name"]?.jsonPrimitive?.contentOrNull ?: return@asset null
                val url = ao["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@asset null
                val digest = ao["digest"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ReleaseAsset(name, ao["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L, url, digest)
            } ?: emptyList()
            ReleaseItem(
                tagName = tag,
                publishedAt = o["published_at"]?.jsonPrimitive?.contentOrNull,
                prerelease = o["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false,
                notes = o["body"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                assets = assets,
                htmlUrl = o["html_url"]?.jsonPrimitive?.contentOrNull,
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
            language = o["language"]?.jsonPrimitive?.contentOrNull,
            license = runCatching {
                o["license"]?.jsonObject?.get("spdx_id")?.jsonPrimitive?.contentOrNull
            }.getOrNull()?.takeIf { it != "NOASSERTION" },
            forks = o["forks_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
            isFork = o["fork"]?.jsonPrimitive?.booleanOrNull ?: false,
            defaultBranch = o["default_branch"]?.jsonPrimitive?.contentOrNull,
            topics = runCatching {
                o["topics"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
            }.getOrNull() ?: emptyList(),
            archived = o["archived"]?.jsonPrimitive?.booleanOrNull ?: false,
            isPrivate = o["private"]?.jsonPrimitive?.booleanOrNull ?: false,
            visibility = o["visibility"]?.jsonPrimitive?.contentOrNull,
            homepage = o["homepage"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            updatedAt = o["updated_at"]?.jsonPrimitive?.contentOrNull,
            openIssues = o["open_issues_count"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
            parentFullName = runCatching {
                o["parent"]?.jsonObject?.get("full_name")?.jsonPrimitive?.contentOrNull
            }.getOrNull()?.takeIf { it.isNotBlank() },
        )
    }

    /** 解析 /users/{owner} 的公开资料，只取页面要显示的部分。 */
    fun parseUserProfile(el: JsonElement, fallbackLogin: String): UserProfile? {
        val o = runCatching { el.jsonObject }.getOrNull() ?: return null
        return UserProfile(
            login = o["login"]?.jsonPrimitive?.contentOrNull ?: fallbackLogin,
            name = o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            avatarUrl = o["avatar_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            bio = o["bio"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            htmlUrl = o["html_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            isOrganization = o["type"]?.jsonPrimitive?.contentOrNull.equals("Organization", ignoreCase = true),
        )
    }

    /** 公开的作者资料；失败返回 null，页面照常用登录名展示。 */
    fun userProfile(
        owner: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
    ): UserProfile? {
        val el = fetch("users/${enc(owner)}", endpoints, token) ?: return null
        return parseUserProfile(el, owner)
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

    /** 仓库 README 原文（GitHub API 返回 base64 content），默认保留到 20 万字符供原生渲染。 */
    fun readme(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        maxChars: Int = 200_000,
    ): String? {
        val el = fetch("repos/${enc(owner)}/${enc(repo)}/readme", endpoints, token) ?: return null
        return parseReadme(el, maxChars)
    }

    fun parseReadme(el: JsonElement, maxChars: Int = 200_000): String? {
        val o = runCatching { el.jsonObject }.getOrNull() ?: return null
        if (o["encoding"]?.jsonPrimitive?.contentOrNull != "base64") return null
        val raw = o["content"]?.jsonPrimitive?.contentOrNull ?: return null
        val text = runCatching {
            String(java.util.Base64.getMimeDecoder().decode(raw), Charsets.UTF_8)
        }.getOrNull() ?: return null
        val clean = text.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (clean.isEmpty()) return null
        val limit = maxChars.coerceAtLeast(200)
        return if (clean.length <= limit) clean else clean.take(limit).trimEnd() + "\n\n…（README 较长，只显示前面部分）"
    }

    /** 用已保存/刚输入的 token 直连校验 /user，不经过任何第三方节点。 */
    fun checkToken(token: String): TokenCheck {
        val t = token.trim()
        if (t.isEmpty()) return TokenCheck(false, message = "先输入或保存 token")
        if (t.any { it.isWhitespace() }) return TokenCheck(false, message = "token 里不能有空格或换行")
        val raw = getRaw("$API/user", t)
        return parseTokenResult(raw.code, raw.text, raw.limit, raw.remaining)
    }

    fun parseTokenResult(code: Int, body: String?, limit: Int?, remaining: Int?): TokenCheck {
        if (code !in 200..299) {
            val message = when (code) {
                401 -> "token 无效或已过期（401）"
                403 -> "token 被拒绝（403）"
                0 -> "直连 api.github.com 失败，检查网络后重试"
                else -> "接口返回 HTTP $code"
            }
            return TokenCheck(false, message = message, unauthorized = code == 401)
        }
        val login = runCatching {
            json.parseToJsonElement(body.orEmpty()).jsonObject["login"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return TokenCheck(true, login = login, limit = limit, remaining = remaining)
    }

    /** 应用内更新检查：从中性服务读取最新正式发布元数据，优先匹配 mirrorhub-<version>.apk。 */
    fun latestAppRelease(): AppUpdate? {
        val text = runCatching {
            getText("${Feedback.SERVICE_BASE}/v1/app-release", connectTimeoutMs = 5_000, readTimeoutMs = 8_000)
        }.getOrNull() ?: return null
        val el = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return null
        return parseAppUpdate(el)
    }

    fun parseAppUpdate(el: JsonElement?): AppUpdate? {
        val o = runCatching { el?.jsonObject }.getOrNull() ?: return null
        if (o["draft"]?.jsonPrimitive?.booleanOrNull == true) return null
        if (o["prerelease"]?.jsonPrimitive?.booleanOrNull == true) return null
        val tag = o["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
        val version = normalizeVersion(tag)
        if (version.isEmpty()) return null
        val notes = o["body"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val htmlUrl = o["html_url"]?.jsonPrimitive?.contentOrNull
        val assets = runCatching { o["assets"]?.jsonArray }.getOrNull().orEmpty()
        val parsed = assets.mapNotNull { a ->
            runCatching {
                val ao = a.jsonObject
                val name = ao["name"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                val url = ao["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                Triple(
                    name,
                    ao["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                    url,
                ) to ao["digest"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
        // 只接受与 Release 版本对得上的 APK，避免多资产时错拿旧版本包
        val picked = parsed.firstOrNull { it.first.first == "mirrorhub-$version.apk" }
            ?: parsed.firstOrNull {
                val name = it.first.first
                name.startsWith("mirrorhub-$version") && name.endsWith(".apk")
            }
            ?: return null
        return AppUpdate(
            tagName = tag,
            version = version,
            notes = notes,
            assetName = picked.first.first,
            assetSize = picked.first.second,
            downloadUrl = picked.first.third,
            digest = picked.second,
            htmlUrl = htmlUrl,
        )
    }

    fun normalizeVersion(v: String): String = v.trim().removePrefix("v").removePrefix("V")

    /** 比较语义化版本；数字段逐段比较，同数字时正式版高于带后缀的预发布版。 */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String): Pair<List<Long>, String> {
            val core = normalizeVersion(v).substringBefore('-').substringBefore('+')
            val nums = core.split('.').map { it.toLongOrNull() ?: 0L }
            val suffix = normalizeVersion(v).substringAfter('-', "").substringBefore('+')
            return nums to suffix
        }
        val (an, asuf) = parts(a)
        val (bn, bsuf) = parts(b)
        for (i in 0 until maxOf(an.size, bn.size)) {
            val x = an.getOrElse(i) { 0L }
            val y = bn.getOrElse(i) { 0L }
            if (x != y) return if (x > y) 1 else -1
        }
        if (asuf == bsuf) return 0
        if (asuf.isEmpty()) return 1
        if (bsuf.isEmpty()) return -1
        return asuf.compareTo(bsuf)
    }

    fun isNewerVersion(latest: String?, current: String?): Boolean {
        if (latest.isNullOrBlank() || current.isNullOrBlank()) return false
        return compareVersions(latest, current) > 0
    }

    /** tag 的源码包地址，Release 没挂文件时的兜底下载。 */
    fun sourceZip(owner: String, repo: String, tag: String): String =
        "https://github.com/$owner/$repo/archive/refs/tags/$tag.zip"

    fun sourceTar(owner: String, repo: String, tag: String): String =
        "https://github.com/$owner/$repo/archive/refs/tags/$tag.tar.gz"

    /**
     * 把 Release 和 tag 合成一张版本表。
     * 两边有重复 tag 时以 Release 为准，不重复出两行；
     * 排序按发布时间倒序，没有发布时间的（仅 tag 且查不到日期）排最后。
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
                releaseUrl = r.htmlUrl,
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
        return sortVersions(out)
    }

    /**
     * 版本表排序：有发布时间的在前，新的在上；没有时间（仅 tag 且查不到日期）的排最后，保持原顺序。
     */
    fun sortVersions(versions: List<VersionEntry>): List<VersionEntry> {
        fun epochMs(v: VersionEntry): Long? =
            v.publishedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        val dated = versions
            .mapNotNull { v -> epochMs(v)?.let { v to it } }
            .sortedByDescending { it.second }
            .map { it.first }
        val undated = versions.filter { epochMs(it) == null }
        return dated + undated
    }

    /** 解析 /tags 的返回，保留 tag 名和 commit sha。 */
    fun parseTagRefs(el: JsonElement): List<TagRef> {
        val arr = runCatching { el.jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { item ->
            runCatching {
                val o = item.jsonObject
                val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                val sha = o["commit"]?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull
                TagRef(name, sha)
            }.getOrNull()
        }
    }

    /** 解析 /tags 的返回，只留名字。 */
    fun parseTagNames(el: JsonElement): List<String> = parseTagRefs(el).map { it.name }

    /** 解析 /commits 的返回，取 sha 和提交时间。 */
    fun parseCommitDates(el: JsonElement): List<CommitMeta> {
        val arr = runCatching { el.jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { item ->
            runCatching {
                val o = item.jsonObject
                val sha = o["sha"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                val date = parseCommitDate(item) ?: return@runCatching null
                CommitMeta(sha, date)
            }.getOrNull()
        }
    }

    /** 用 tag 的 commit sha 去最近提交列表里对日期，一条接口翻页能覆盖大量 tag。 */
    fun matchTagDates(tags: List<TagRef>, commits: Map<String, String>): Map<String, String> =
        tags.mapNotNull { t ->
            val sha = t.sha ?: return@mapNotNull null
            val date = commits[sha] ?: return@mapNotNull null
            t.name to date
        }.toMap()

    /**
     * 逐页取，取到不满一页就停。
     * truncated 表示「后面可能还有」：翻到上限，或者某一页整个失败（已取到的照用）。
     */
    fun <T> collectPages(
        maxPages: Int,
        perPage: Int,
        load: (Int) -> List<T>?,
    ): Paged<T> {
        val items = mutableListOf<T>()
        for (page in 1..maxPages) {
            val got = load(page) ?: break
            items += got
            if (got.size < perPage) return Paged(items, false)
        }
        return Paged(items, true)
    }

    /**
     * 连续翻页后按策略过滤；如果整批都被过滤且后面还有页，继续往后翻，
     * 避免返回空列表却仍保留 hasMore，让用户反复点「加载更多」。
     */
    fun <T> collectAllowedPageBatch(
        startPage: Int,
        maxPages: Int,
        perPage: Int,
        maxRuns: Int = 3,
        load: (Int) -> List<T>?,
        allowed: (T) -> Boolean,
    ): PageBatch<T> {
        var start = startPage.coerceAtLeast(1)
        var last: PageBatch<T>? = null
        repeat(maxRuns.coerceAtLeast(1)) {
            val batch = collectPageBatch(start, maxPages, perPage, load)
            val kept = batch.items.filter(allowed)
            val result = batch.copy(items = kept)
            last = result
            if (kept.isNotEmpty() || !batch.hasMore || batch.failed) return result
            start = batch.nextPage
        }
        return last ?: PageBatch(emptyList(), start, false)
    }

    /**
     * 搜索接口同样按策略过滤；空页且还有后续页时继续翻，直到拿到可见结果或没有下一页。
     * 返回的 page 是实际取到的页号，调用方下一次加载更多从 page + 1 开始。
     * 任意一页请求失败都返回 null，不能把失败伪装成成功空结果。
     */
    fun <T> scanAllowedPages(
        startPage: Int,
        maxPages: Int = 5,
        load: (Int) -> Paged<T>?,
        allowed: (T) -> Boolean,
    ): Paged<T>? {
        var page = startPage.coerceAtLeast(1)
        var last: Paged<T>? = null
        repeat(maxPages.coerceAtLeast(1)) {
            val loaded = load(page) ?: return null
            val kept = loaded.items.filter(allowed)
            val result = loaded.copy(items = kept, page = page)
            if (kept.isNotEmpty() || !loaded.truncated) return result
            last = result
            page++
        }
        return last
    }

    /**
     * 从 startPage 开始连续翻最多 maxPages 页。中途失败时保留已取到的条目，
     * nextPage 指向失败的那一页，hasMore 保持 true，用户重试不会跳页。
     */
    fun <T> collectPageBatch(
        startPage: Int,
        maxPages: Int,
        perPage: Int,
        load: (Int) -> List<T>?,
    ): PageBatch<T> {
        val items = mutableListOf<T>()
        var page = startPage.coerceAtLeast(1)
        var failed = false
        var hasMore = false
        repeat(maxPages) {
            val got = load(page)
            if (got == null) {
                failed = true
                hasMore = true
                return PageBatch(items, page, hasMore, failed)
            }
            items += got
            page++
            if (got.size < perPage) {
                return PageBatch(items, page, false, false)
            }
            hasMore = true
        }
        return PageBatch(items, page, hasMore, failed)
    }

    /** 项目的 Release 列表，最新的在前；一页 100 条，最多翻 MAX_VERSION_PAGES 页 */
    fun releases(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 100,
        maxPages: Int = MAX_VERSION_PAGES,
    ): Paged<ReleaseItem> = collectPages(maxPages, perPage) { page ->
        val el = fetch("repos/${enc(owner)}/${enc(repo)}/releases?per_page=$perPage&page=$page", endpoints, token)
        el?.let { parseReleases(it) }
    }

    /** 从 startPage 开始拉一批 Release，供版本表按需加载更多。 */
    fun releasesBatch(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        startPage: Int = 1,
        maxPages: Int = MAX_VERSION_PAGES,
        perPage: Int = 100,
    ): PageBatch<ReleaseItem> = collectPageBatch(startPage, maxPages, perPage) { page ->
        val el = fetch("repos/${enc(owner)}/${enc(repo)}/releases?per_page=$perPage&page=$page", endpoints, token)
        el?.let { parseReleases(it) }
    }

    /** 项目的 tag 名与指向的 commit sha，最新的在前 */
    fun tagsDetailed(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 100,
        maxPages: Int = MAX_VERSION_PAGES,
    ): Paged<TagRef> = collectPages(maxPages, perPage) { page ->
        val el = fetch("repos/${enc(owner)}/${enc(repo)}/tags?per_page=$perPage&page=$page", endpoints, token)
        el?.let { parseTagRefs(it) }
    }

    /** 从 startPage 开始拉一批 tag，供版本表按需加载更多。 */
    fun tagsDetailedBatch(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        startPage: Int = 1,
        maxPages: Int = MAX_VERSION_PAGES,
        perPage: Int = 100,
    ): PageBatch<TagRef> = collectPageBatch(startPage, maxPages, perPage) { page ->
        val el = fetch("repos/${enc(owner)}/${enc(repo)}/tags?per_page=$perPage&page=$page", endpoints, token)
        el?.let { parseTagRefs(it) }
    }

    /** 项目的 tag 名列表，最新的在前 */
    fun tags(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 100,
        maxPages: Int = MAX_VERSION_PAGES,
    ): Paged<String> = tagsDetailed(owner, repo, endpoints, token, perPage, maxPages).let { Paged(it.items.map { t -> t.name }, it.truncated) }

    /** 最近若干页提交的 sha -> 提交时间，用来批量补 tag 日期。 */
    fun recentCommitDates(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 100,
        maxPages: Int = MAX_VERSION_PAGES,
    ): Map<String, String> = collectPages(maxPages, perPage) { page ->
        val el = fetch("repos/${enc(owner)}/${enc(repo)}/commits?per_page=$perPage&page=$page", endpoints, token)
        el?.let { parseCommitDates(it) }
    }.items.associate { it.sha to it.date }

    /** 提交时间：annotated tag 走 commits 接口会自动解引用到它指的那次提交 */
    fun parseCommitDate(el: JsonElement): String? =
        runCatching {
            val commit = el.jsonObject["commit"]?.jsonObject ?: return@runCatching null
            val committer = commit["committer"]?.jsonObject?.get("date")?.jsonPrimitive?.contentOrNull
            committer ?: commit["author"]?.jsonObject?.get("date")?.jsonPrimitive?.contentOrNull
        }.getOrNull()

    /** 单个 tag 的提交时间；tag-only 的版本行拿它补日期 */
    fun tagDate(
        owner: String,
        repo: String,
        tag: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
    ): String? = fetch("repos/${enc(owner)}/${enc(repo)}/commits/${enc(tag)}?per_page=1", endpoints, token)
        ?.let { parseCommitDate(it) }

    /** 把查到的日期填进 tag-only 的版本行，Release 行和已有日期的不动 */
    fun withTagDates(versions: List<VersionEntry>, dates: Map<String, String>): List<VersionEntry> =
        sortVersions(versions.map { v ->
            if (v.fromRelease || v.publishedAt != null) return@map v
            val date = dates[v.tag] ?: return@map v
            v.copy(publishedAt = date)
        })

    /** 项目最新的 tag 名，没有 tag 或请求全失败返回 null。 */
    fun latestTag(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
    ): String? = tags(owner, repo, endpoints, token, perPage = 10, maxPages = 1).items.firstOrNull()

    /** 项目最新的正式 Release tag，没有 Release 或请求失败返回 null。 */
    fun latestReleaseTag(
        owner: String,
        repo: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
    ): String? = releases(owner, repo, endpoints, token, perPage = 1, maxPages = 1)
        .items.firstOrNull()?.tagName

    /** 按关键词搜仓库（名称、描述等），默认按相关度排序。 */
    fun searchRepos(
        query: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 20,
        page: Int = 1,
    ): Paged<RepoItem>? {
        val q = query.trim()
        if (q.isEmpty()) return null
        return scanAllowedPages(page, maxPages = 5, load = { p ->
            fetch("search/repositories?q=${enc(q)}&per_page=$perPage&page=$p", endpoints, token)
                ?.let { parseSearchRepos(it, p, perPage) }
        }) { RepoAccessPolicy.isAllowedFullName(it.fullName) }
    }

    /** 按关键词搜作者，默认按相关度排序。 */
    fun searchUsers(
        query: String,
        endpoints: List<ApiEndpoint> = emptyList(),
        token: String? = null,
        perPage: Int = 20,
        page: Int = 1,
    ): Paged<UserProfile>? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val el = fetch("search/users?q=${enc(q)}&per_page=$perPage&page=${page.coerceAtLeast(1)}", endpoints, token) ?: return null
        return parseSearchUsers(el, page, perPage)
    }

    private fun hasMoreSearch(root: JsonObject, itemCount: Int, page: Int, perPage: Int): Boolean {
        val total = root["total_count"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
        if (total != null) {
            val maxReachable = 1000L // GitHub Search API 只允许翻到前 1000 条
            return page.toLong() * perPage < minOf(total, maxReachable)
        }
        return itemCount >= perPage
    }

    fun parseSearchRepos(el: JsonElement, page: Int = 1, perPage: Int = 20): Paged<RepoItem>? {
        val root = runCatching { el.jsonObject }.getOrNull() ?: return null
        val items = runCatching { root["items"]?.jsonArray }.getOrNull() ?: return null
        return Paged(items.mapNotNull { parseRepoItem(it) }, hasMoreSearch(root, items.size, page, perPage), page)
    }

    fun parseSearchUsers(el: JsonElement, page: Int = 1, perPage: Int = 20): Paged<UserProfile>? {
        val root = runCatching { el.jsonObject }.getOrNull() ?: return null
        val items = runCatching { root["items"]?.jsonArray }.getOrNull() ?: return null
        val users = items.mapNotNull { item ->
            val o = runCatching { item.jsonObject }.getOrNull() ?: return@mapNotNull null
            val login = o["login"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            UserProfile(
                login = login,
                avatarUrl = o["avatar_url"]?.jsonPrimitive?.contentOrNull,
                htmlUrl = o["html_url"]?.jsonPrimitive?.contentOrNull,
                isOrganization = o["type"]?.jsonPrimitive?.contentOrNull.equals("Organization", ignoreCase = true),
            )
        }
        return Paged(users, hasMoreSearch(root, items.size, page, perPage), page)
    }

    // ---------- GitHub Device Flow（不需要 Client Secret，直连 github.com） ----------

    private fun postGitHubForm(url: String, body: String): Raw {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.doOutput = true
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            conn.setRequestProperty("User-Agent", "MirrorHub-Client")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching {
                stream?.use { HttpLimits.readText(it, 16_384) }
            }.getOrNull()
            Raw(code, text)
        } catch (e: Exception) {
            Raw(0, null)
        } finally {
            conn.disconnect()
        }
    }

    /** 申请一次性设备码与用户验证码，返回的验证页固定为 GitHub 官方地址。 */
    fun requestDeviceCode(scope: String = GitHubOAuth.DEFAULT_SCOPE): GitHubOAuth.DeviceCodeResult {
        val clientId = GitHubOAuth.CLIENT_ID.trim()
        if (clientId.isEmpty()) {
            return GitHubOAuth.DeviceCodeResult.Failure("未配置 GitHub OAuth Client ID")
        }
        val raw = postGitHubForm(GitHubOAuth.DEVICE_CODE_URL, GitHubOAuth.deviceCodeBody(clientId, scope))
        return GitHubOAuth.parseDeviceCodeResponse(raw.code, raw.text)
    }

    /** 轮询一次设备码换 token；返回 Pending 表示用户还在浏览器里授权。 */
    fun pollDeviceToken(deviceCode: String): GitHubOAuth.DeviceTokenResult {
        val clientId = GitHubOAuth.CLIENT_ID.trim()
        if (clientId.isEmpty()) {
            return GitHubOAuth.DeviceTokenResult.Failure("未配置 GitHub OAuth Client ID", permanent = true)
        }
        val raw = postGitHubForm(GitHubOAuth.ACCESS_TOKEN_URL, GitHubOAuth.deviceTokenBody(clientId, deviceCode))
        return GitHubOAuth.parseDeviceTokenResponse(raw.code, raw.text)
    }

    /** 用 refresh token 换新的 access token + refresh token；刷新令牌会轮换，调用方需立即保存。 */
    fun refreshOAuthToken(refreshToken: String): GitHubOAuth.TokenResult {
        val clientId = GitHubOAuth.CLIENT_ID.trim()
        if (clientId.isEmpty()) {
            return GitHubOAuth.TokenResult.Failure("未配置 GitHub OAuth Client ID", permanent = true)
        }
        val raw = postGitHubForm(
            GitHubOAuth.ACCESS_TOKEN_URL,
            GitHubOAuth.refreshBody(clientId, refreshToken),
        )
        return GitHubOAuth.parseTokenResponse(raw.code, raw.text)
    }

    // ---------- 星标（需要用户 token，只直连 api.github.com） ----------

    private class DirectResult(val code: Int, val text: String?)

    /** 只直连 api.github.com 的空 body PUT/DELETE；用于星标这种没有返回内容的接口。 */
    private fun sendDirect(method: String, url: String, token: String): DirectResult {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "MirrorHub-Client")
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (method == "PUT") {
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(0)
                conn.outputStream.use { }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching { stream?.use { HttpLimits.readText(it, 16_384) } }.getOrNull()
            DirectResult(code, text)
        } catch (e: Exception) {
            DirectResult(0, null)
        } finally {
            conn.disconnect()
        }
    }

    /** 当前用户是否已星标该仓库：保留 401/网络错误状态码，供登录态层决定续期或退出。 */
    fun starStatusResult(owner: String, repo: String, token: String): AuthApiResult<Boolean> {
        if (token.isBlank()) return AuthApiResult(400)
        val raw = getRaw("$API/user/starred/${enc(owner)}/${enc(repo)}", token)
        return when (raw.code) {
            204 -> AuthApiResult(204, true)
            404 -> AuthApiResult(404, false)
            else -> AuthApiResult(raw.code)
        }
    }

    /** 当前用户是否已星标该仓库：true / false；请求失败或 token 无权限时返回 null。 */
    fun starStatus(owner: String, repo: String, token: String): Boolean? =
        starStatusResult(owner, repo, token).value

    /** 星标或取消星标；成功返回 2xx 状态，401 由调用方触发一次续期重试。 */
    fun setStarResult(owner: String, repo: String, starred: Boolean, token: String): AuthApiResult<Unit> {
        if (token.isBlank()) return AuthApiResult(400)
        val method = if (starred) "PUT" else "DELETE"
        val result = sendDirect(method, "$API/user/starred/${enc(owner)}/${enc(repo)}", token)
        return AuthApiResult(result.code, if (result.code in 200..299) Unit else null)
    }

    /** 星标或取消星标；成功返回 true。 */
    fun setStar(owner: String, repo: String, starred: Boolean, token: String): Boolean =
        setStarResult(owner, repo, starred, token).ok

    /** 读取当前用户的星标仓库（最多 maxPages 页，每页 perPage 个）；保留失败状态码。 */
    fun starredReposResult(token: String, perPage: Int = 100, maxPages: Int = 3): AuthApiResult<Paged<RepoItem>> {
        if (token.isBlank()) return AuthApiResult(400)
        val items = ArrayList<RepoItem>()
        var truncated = false
        var page = 1
        while (page <= maxPages) {
            val raw = getRaw("$API/user/starred?per_page=$perPage&page=$page", token)
            if (raw.code != 200 || raw.text == null) return AuthApiResult(raw.code)
            val arr = runCatching { json.parseToJsonElement(raw.text).jsonArray }.getOrNull()
                ?: return AuthApiResult(-1)
            val parsed = arr.mapNotNull { parseRepoItem(it) }
            items.addAll(parsed.filter { RepoAccessPolicy.isAllowedFullName(it.fullName) })
            if (parsed.size < perPage) break
            if (page == maxPages) truncated = true
            page++
        }
        return AuthApiResult(200, Paged(items, truncated))
    }

    /** 读取当前用户的星标仓库；失败返回 null。 */
    fun starredRepos(token: String, perPage: Int = 100, maxPages: Int = 3): Paged<RepoItem>? =
        starredReposResult(token, perPage, maxPages).value

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

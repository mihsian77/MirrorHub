package io.github.mihsian77.mirrorhub

import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 查 GitHub 公开接口，给收藏功能用：作者有没有新仓库、项目有没有新 tag。
 *
 * 走 api.github.com 直连，不走节点池——节点只代理文件，不代理 API。
 * 不带 token 时限流 60 次/小时，失败一律返回 null，由调用方提示。
 */
object GitHubApi {
    const val API = "https://api.github.com"

    data class RepoItem(
        val fullName: String,
        val createdAt: String?,
        val description: String?,
        val isFork: Boolean = false,
    )

    private fun get(url: String, token: String?): String? {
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
        } finally {
            conn.disconnect()
        }
    }

    /** 作者名下的仓库，按创建时间倒序；type=owner 排除 fork，避免把 fork 时间当成新项目。 */
    fun ownerRepos(owner: String, token: String? = null, perPage: Int = 30): List<RepoItem> {
        val url = "$API/users/${enc(owner)}/repos?type=owner&sort=created&direction=desc&per_page=$perPage"
        val text = get(url, token) ?: return emptyList()
        return json.parseToJsonElement(text).jsonArray.mapNotNull { el ->
            val o = el.jsonObject
            val name = o["full_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            RepoItem(
                fullName = name,
                createdAt = o["created_at"]?.jsonPrimitive?.contentOrNull,
                description = o["description"]?.jsonPrimitive?.contentOrNull,
                isFork = o["fork"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
    }

    /** 项目最新的 tag 名，没有 tag 或请求失败返回 null。 */
    fun latestTag(owner: String, repo: String, token: String? = null): String? {
        val url = "$API/repos/${enc(owner)}/${enc(repo)}/tags?per_page=10"
        val text = get(url, token) ?: return null
        return json.parseToJsonElement(text).jsonArray
            .firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

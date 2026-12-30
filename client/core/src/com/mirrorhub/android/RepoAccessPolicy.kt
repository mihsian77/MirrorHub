package com.mirrorhub.android

import java.net.URLDecoder

/**
 * 仓库展示与加速范围策略。
 *
 * 默认屏蔽 mihsian77 名下的仓库，只放行 mihsian77/MirrorHub。
 * 只约束客户端的展示、打开和新建下载入口，不是 GitHub 权限控制；
 * 公开仓库仍可直接通过 GitHub 或第三方工具访问。
 */
object RepoAccessPolicy {
    /** 默认屏蔽的 GitHub owner（大小写不敏感）。 */
    val blockedOwners: Set<String> = setOf("mihsian77")

    /** 在屏蔽 owner 下显式放行的 owner/repo（大小写不敏感）。 */
    val allowedRepos: Set<String> = setOf("mihsian77/mirrorhub")

    const val BLOCKED_MESSAGE = "该仓库不在 MirrorHub 当前开放范围内"

    private fun decode(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

    fun normalizeOwner(raw: String): String = decode(raw).trim().trim('/').lowercase()

    fun normalizeRepo(raw: String): String = decode(raw).trim().trim('/').lowercase().removeSuffix(".git")

    private fun blockedKey(owner: String, repo: String): String? {
        val o = normalizeOwner(owner)
        val r = normalizeRepo(repo)
        if (o.isEmpty() || r.isEmpty()) return null
        return "$o/$r"
    }

    /** owner 是否在默认屏蔽列表中。 */
    fun isBlockedOwner(owner: String): Boolean = normalizeOwner(owner) in blockedOwners

    /** 该 owner/repo 是否应屏蔽；owner/repo 为空（例如作者主页）不在这里拦。 */
    fun isBlocked(owner: String, repo: String): Boolean {
        val key = blockedKey(owner, repo) ?: return false
        val o = normalizeOwner(owner)
        if (o !in blockedOwners) return false
        return key !in allowedRepos
    }

    fun isBlockedFullName(fullName: String): Boolean {
        val parts = decode(fullName).trim().trim('/').split('/').filter { it.isNotEmpty() }
        if (parts.size < 2) return false
        return isBlocked(parts[0], parts[1])
    }

    fun isAllowedFullName(fullName: String): Boolean = !isBlockedFullName(fullName)

    /** GitHubUrl 解析出的 GitHub 仓库目标；作者主页、非 GitHub 直链和其他类型不按仓库屏蔽。 */
    fun isBlockedTarget(target: GitHubUrl): Boolean {
        val owner = decode(target.owner)
        val repo = decode(target.repo)
        if (owner.contains('/')) return isBlockedFullName("$owner/$repo")
        if (owner.isBlank() || repo.isBlank()) return false
        return isBlocked(owner, repo)
    }

    /** 下载队列里存的是完整链接；解析失败或非仓库链接不按策略拦截。 */
    fun isBlockedUrl(url: String): Boolean =
        runCatching { isBlockedTarget(GitHubUrl.parse(url)) }.getOrDefault(false)

    fun <T> filterAllowed(items: List<T>, fullName: (T) -> String): List<T> =
        items.filter { isAllowedFullName(fullName(it)) }
}

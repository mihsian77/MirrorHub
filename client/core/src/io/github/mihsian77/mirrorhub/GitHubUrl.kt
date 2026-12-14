package io.github.mihsian77.mirrorhub

/**
 * 把用户粘贴的 GitHub 地址拆成拼模板要用的几段。
 *
 * 支持的形态：
 *   https://github.com/{owner}/{repo}/releases/download/{tag}/{file}
 *   https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}
 *   https://github.com/{owner}/{repo}/raw/{ref}/{path}
 *   https://github.com/{owner}/{repo}/blob/{ref}/{path}
 *   https://github.com/{owner}/{repo}
 *   https://github.com/{owner}（作者主页，只用来拉仓库列表）
 *
 * 解析不了的返回 kind=UNKNOWN，调用方按原样透传，不做猜测。
 */
data class GitHubUrl(
    val original: String,
    val owner: String,
    val repo: String,
    val ref: String?,
    val path: String?,
    val kind: Kind,
) {
    enum class Kind { RAW, RELEASE, BLOB, REPO, AUTHOR, UNKNOWN }

    companion object {
        private fun normalizeHost(host: String) = host.lowercase()

        fun parse(input: String): GitHubUrl {
            val trimmed = input.trim()
            val withoutFragment = trimmed.substringBefore('#').substringBefore('?')
            val noScheme = withoutFragment
                .removePrefix("https://")
                .removePrefix("http://")
            val segments = noScheme.split('/').filter { it.isNotEmpty() }
            if (segments.size < 2) return unknown(trimmed)

            val host = normalizeHost(segments[0])
            if (host != "github.com" && host != "raw.githubusercontent.com") return unknown(trimmed)
            if (segments.size == 2) {
                // github.com/{owner}：作者主页，留给作者页拉仓库列表
                return if (host == "github.com") {
                    GitHubUrl(trimmed, segments[1], "", null, null, Kind.AUTHOR)
                } else {
                    unknown(trimmed)
                }
            }

            val owner = segments[1]
            val repo = segments[2].removeSuffix(".git")
            if (owner.isEmpty() || repo.isEmpty()) return unknown(trimmed)

            if (host == "raw.githubusercontent.com") {
                if (segments.size < 4) return unknown(trimmed)
                val ref = segments[3].ifEmpty { null }
                val path = segments.drop(4).joinToString("/").ifEmpty { null }
                return GitHubUrl(trimmed, owner, repo, ref, path, Kind.RAW)
            }

            if (host == "github.com") {
                // 少于 5 段说明只有 {owner}/{repo} 本身，按仓库克隆处理
                if (segments.size < 5) {
                    return GitHubUrl(trimmed, owner, repo, null, null, Kind.REPO)
                }
                return when (segments[3]) {
                    "releases" -> {
                        // github.com/{owner}/{repo}/releases/download/{tag}/{file}
                        if (segments.size < 7 || segments[4] != "download") return unknown(trimmed)
                        val ref = segments[5]
                        val path = segments.drop(6).joinToString("/").ifEmpty { null }
                        GitHubUrl(trimmed, owner, repo, ref, path, Kind.RELEASE)
                    }
                    "raw" -> GitHubUrl(trimmed, owner, repo, segments[4], segments.drop(5).joinToString("/").ifEmpty { null }, Kind.RAW)
                    "blob" -> GitHubUrl(trimmed, owner, repo, segments[4], segments.drop(5).joinToString("/").ifEmpty { null }, Kind.BLOB)
                    else -> GitHubUrl(trimmed, owner, repo, null, null, Kind.REPO)
                }
            }

            return unknown(trimmed)
        }

        private fun unknown(original: String) =
            GitHubUrl(original, "", "", null, null, Kind.UNKNOWN)
    }
}

package com.mirrorhub.android

/**
 * 把用户粘贴的 GitHub 地址拆成拼模板要用的几段。
 *
 * 支持的形态：
 *   https://github.com/{owner}/{repo}/releases/download/{tag}/{file}
 *   https://github.com/{owner}/{repo}/releases/latest（只打开仓库版本表，不当直链下载）
 *   https://github.com/{owner}/{repo}/releases/tag/{tag}（只打开仓库版本表）
 *   https://github.com/{owner}/{repo}/archive/refs/tags/{tag}.zip
 *   https://codeload.github.com/{owner}/{repo}/{zip|tar.gz}/{ref}
 *   https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}
 *   https://github.com/{owner}/{repo}/raw/{ref}/{path}
 *   https://github.com/{owner}/{repo}/blob/{ref}/{path}（统一转成 raw 地址，避免镜像返回 HTML）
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
    /** 直链展示用主机名（不含 query）；GitHub 地址为空 */
    val host: String = "",
    /** 直链展示/兜底文件名；GitHub 地址为空 */
    val fileName: String? = null,
) {
    enum class Kind { RAW, RELEASE, ARCHIVE, RELEASE_PAGE, BLOB, REPO, AUTHOR, UNKNOWN, DIRECT, UNSUPPORTED }

    companion object {
        private fun normalizeHost(host: String) = host.lowercase()

        fun parse(input: String): GitHubUrl {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return unknown(trimmed)
            DirectLink.unsupportedScheme(trimmed)?.let { scheme ->
                return GitHubUrl(trimmed, scheme, "", null, null, Kind.UNSUPPORTED, host = scheme)
            }
            val directHttp = DirectLink.parseHttp(trimmed)
            if (directHttp != null && directHttp.host !in DirectLink.GITHUB_HOSTS) {
                val name = directHttp.fileName ?: DirectLink.FALLBACK_NAME
                return GitHubUrl(
                    directHttp.url, directHttp.displayHost, "", null, name, Kind.DIRECT,
                    host = directHttp.displayHost, fileName = name,
                )
            }
            // 查询串和锚点不参与解析，也不交给镜像节点：blob?plain=1 会变成 HTML，?token=... 更不能外传
            val clean = trimmed.substringBefore('#').substringBefore('?').trimEnd('/')
            val noScheme = clean
                .removePrefix("https://")
                .removePrefix("http://")
            val segments = noScheme.split('/').filter { it.isNotEmpty() }
            if (segments.size < 2) return unknown(trimmed)

            val host = normalizeHost(segments[0])
            if (host == "raw.githubusercontent.com") {
                if (segments.size < 4) return unknown(trimmed)
                val owner = segments[1]
                val repo = segments[2].removeSuffix(".git")
                if (owner.isEmpty() || repo.isEmpty()) return unknown(trimmed)
                val ref = segments[3].ifEmpty { null }
                val path = segments.drop(4).joinToString("/").ifEmpty { null }
                return GitHubUrl(clean, owner, repo, ref, path, Kind.RAW)
            }

            if (host == "codeload.github.com") {
                if (segments.size < 5) return unknown(trimmed)
                val owner = segments[1]
                val repo = segments[2].removeSuffix(".git")
                val format = segments[3]
                if (owner.isEmpty() || repo.isEmpty()) return unknown(trimmed)
                if (format != "zip" && format != "tar.gz" && format != "tar.bz2") return unknown(trimmed)
                val rest = segments.drop(4).joinToString("/")
                val stem = rest.substringAfterLast('/')
                if (stem.isBlank()) return unknown(trimmed)
                return GitHubUrl(clean, owner, repo, rest, "$repo-$stem.$format", Kind.ARCHIVE)
            }

            if (host != "github.com") return unknown(trimmed)
            if (segments.size == 2) {
                // github.com/{owner}：作者主页，留给作者页拉仓库列表
                return GitHubUrl(clean, segments[1], "", null, null, Kind.AUTHOR)
            }

            val owner = segments[1]
            val repo = segments[2].removeSuffix(".git")
            if (owner.isEmpty() || repo.isEmpty()) return unknown(trimmed)

            if (segments.size < 4) {
                return GitHubUrl(clean, owner, repo, null, null, Kind.REPO)
            }
            return when (segments[3]) {
                "releases" -> parseReleases(clean, owner, repo, segments)
                "raw" -> {
                    if (segments.size < 5) return unknown(trimmed)
                    val ref = segments[4]
                    val path = segments.drop(5).joinToString("/").ifEmpty { null }
                    GitHubUrl(clean, owner, repo, ref, path, Kind.RAW)
                }
                "blob" -> {
                    if (segments.size < 6) return unknown(trimmed)
                    val ref = segments[4]
                    val path = segments.drop(5).joinToString("/")
                    if (path.isBlank()) return unknown(trimmed)
                    val raw = "https://raw.githubusercontent.com/$owner/$repo/$ref/$path"
                    GitHubUrl(raw, owner, repo, ref, path, Kind.RAW)
                }
                "archive" -> {
                    if (segments.size < 5) return unknown(trimmed)
                    val tail = segments.drop(4).joinToString("/")
                    val file = segments.last()
                    if (file.isBlank()) return unknown(trimmed)
                    GitHubUrl(clean, owner, repo, tail, "$repo-$file", Kind.ARCHIVE)
                }
                else -> GitHubUrl(clean, owner, repo, null, null, Kind.REPO)
            }
        }

        private fun parseReleases(clean: String, owner: String, repo: String, segments: List<String>): GitHubUrl {
            if (segments.size == 4) {
                return GitHubUrl(clean, owner, repo, null, null, Kind.RELEASE_PAGE)
            }
            return when (segments[4]) {
                "latest" -> {
                    if (segments.size != 5) return unknown(clean)
                    GitHubUrl(clean, owner, repo, null, null, Kind.RELEASE_PAGE)
                }
                "tag" -> {
                    if (segments.size < 6) return unknown(clean)
                    val tag = segments.drop(5).joinToString("/")
                    GitHubUrl(clean, owner, repo, tag, null, Kind.RELEASE_PAGE)
                }
                "download" -> {
                    // github.com/{owner}/{repo}/releases/download/{tag}/{file}
                    if (segments.size < 7) return unknown(clean)
                    val ref = segments[5]
                    val path = segments.drop(6).joinToString("/").ifEmpty { null }
                    GitHubUrl(clean, owner, repo, ref, path, Kind.RELEASE)
                }
                else -> unknown(clean)
            }
        }

        private fun unknown(original: String) =
            GitHubUrl(original, "", "", null, null, Kind.UNKNOWN)
    }
}
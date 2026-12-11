package io.github.mihsian77.mirrorhub

/**
 * 版本表筛选：按 tag 名搜索 + 按类型过滤，两条件是且的关系。
 * 只过滤展示，不改原始列表，切回「全部」还能看到全部。
 */
object VersionFilter {

    const val ALL = ""
    const val RELEASE = "release"
    const val PRERELEASE = "prerelease"
    const val TAG = "tag"

    fun apply(
        versions: List<GitHubApi.VersionEntry>,
        query: String,
        kind: String,
    ): List<GitHubApi.VersionEntry> {
        val q = query.trim().lowercase()
        return versions.filter { v ->
            val kindOk = when (kind) {
                RELEASE -> v.fromRelease && !v.prerelease
                PRERELEASE -> v.prerelease
                TAG -> !v.fromRelease
                else -> true
            }
            kindOk && (q.isEmpty() || v.tag.lowercase().contains(q))
        }
    }
}

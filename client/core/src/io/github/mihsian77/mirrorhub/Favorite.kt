package io.github.mihsian77.mirrorhub

/** 一条收藏：作者或项目，带上次检查的基线。 */
data class Favorite(
    val key: String,
    val type: String,
    val name: String,
    val baselineAt: Long,
    val knownTag: String?,
    val updates: List<String>,
    val checkedAt: Long,
    val error: String?,
    /** 上次记下的最新 Release tag，用来区分「新 Release」和只有新 tag */
    val knownReleaseTag: String? = null,
) {
    val isAuthor: Boolean get() = type == "author"
}

/** 收藏检查的纯逻辑，抽出来便于单测：比较 tag 与 Release 两种更新。 */
object FavoriteCheck {
    data class Result(
        val knownTag: String?,
        val knownReleaseTag: String?,
        val updates: List<String>,
    )

    fun repo(knownTag: String?, knownReleaseTag: String?, latestTag: String?, latestReleaseTag: String?): Result {
        val newTag = latestTag?.takeIf { it.isNotBlank() }
        val newRelease = latestReleaseTag?.takeIf { it.isNotBlank() }
        val updates = mutableListOf<String>()
        // 第一次拿到 tag/Release 只记基线，不把已有内容报成更新
        val baselineTag = knownTag ?: newTag
        val baselineRelease = knownReleaseTag ?: newRelease
        if (knownReleaseTag != null && newRelease != null && newRelease != knownReleaseTag) {
            updates += "新发布 $newRelease"
        }
        if (knownTag != null && newTag != null && newTag != knownTag && newTag != newRelease) {
            updates += "新 tag $newTag"
        }
        return Result(baselineTag, baselineRelease, updates)
    }
}

/** 把输入解析成收藏对象：认 owner、owner/repo 和 github.com 的各种地址。 */
object FavoriteTarget {

    fun parse(input: String): Pair<String, String>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val noScheme = trimmed
            .substringBefore('#')
            .substringBefore('?')
            .removePrefix("https://")
            .removePrefix("http://")
        val seg = noScheme.split('/').filter { it.isNotEmpty() }
        if (seg.isEmpty()) return null

        val host = seg[0].lowercase()
        if (host == "github.com") {
            return when {
                seg.size >= 3 -> "repo" to "${seg[1]}/${seg[2].removeSuffix(".git")}"
                seg.size == 2 && validOwner(seg[1]) -> "author" to seg[1]
                else -> null
            }
        }
        if (host == "raw.githubusercontent.com") {
            return if (seg.size >= 3) {
                "repo" to "${seg[1]}/${seg[2].removeSuffix(".git")}"
            } else null
        }
        // api.github.com/repos/{owner}/{repo}/... 和 api.github.com/users/{owner}
        if (host == "api.github.com") {
            return when {
                seg.size >= 4 && seg[1] == "repos" -> "repo" to "${seg[2]}/${seg[3]}"
                seg.size >= 3 && seg[1] == "users" -> "author" to seg[2]
                else -> null
            }
        }
        // 不认识的域名直接拒掉，别把 example.com/foo 当成项目
        if (seg[0].contains('.')) return null
        return when {
            seg.size >= 2 -> "repo" to "${seg[0]}/${seg[1].removeSuffix(".git")}"
            validOwner(seg[0]) -> "author" to seg[0]
            else -> null
        }
    }

    private fun validOwner(s: String): Boolean =
        s.length in 1..39 && s.matches(Regex("[A-Za-z0-9-]+")) &&
            !s.startsWith("-") && !s.endsWith("-")
}

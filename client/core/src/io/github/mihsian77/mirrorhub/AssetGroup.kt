package io.github.mihsian77.mirrorhub

/**
 * 一个 Release 挂的文件按平台分堆，纯粹为了少滚屏。
 * 分组只影响展示顺序，不合并、不改下载地址，也不丢条目。
 */
object AssetGroup {

    data class Section(val label: String, val assets: List<GitHubApi.ReleaseAsset>)

    private const val ANDROID = "Android"
    private const val WINDOWS = "Windows"
    private const val MACOS = "macOS"
    private const val LINUX = "Linux"
    private const val IOS = "iOS"
    private const val SOURCE = "源码"
    private const val OTHER = "其他"

    private val order = listOf(ANDROID, WINDOWS, MACOS, LINUX, IOS, SOURCE, OTHER)

    private val rules: List<Pair<String, List<String>>> = listOf(
        ANDROID to listOf(".apk", ".aab", "android"),
        WINDOWS to listOf("windows", "win32", "win64", "-win", "_win", ".exe", ".msi"),
        MACOS to listOf("macos", "darwin", "osx", ".dmg", ".pkg"),
        LINUX to listOf("linux", "musl", "gnu", "amd64", "arm64", "x86_64", ".deb", ".rpm", ".appimage"),
        IOS to listOf(".ipa"),
        SOURCE to listOf("source", "src", "-sources", "sources.", ".tar.gz", ".tar.xz"),
    )

    fun kindOf(name: String): String {
        val n = name.lowercase()
        rules.forEach { (label, keys) ->
            if (keys.any { n.contains(it) }) return label
        }
        return OTHER
    }

    fun group(assets: List<GitHubApi.ReleaseAsset>): List<Section> =
        assets.groupBy { kindOf(it.name) }
            .toList()
            .sortedBy { (label, _) -> order.indexOf(label).let { if (it < 0) order.size else it } }
            .map { (label, items) -> Section(label, items) }
}

package com.mirrorhub.android

/**
 * 一个 Release 挂的文件按平台和 ABI 分堆，纯粹为了少滚屏。
 * 分组和筛选只影响展示顺序，不合并、不改下载地址，也不丢条目。
 */
object AssetGroup {

    data class Section(val label: String, val assets: List<GitHubApi.ReleaseAsset>)

    const val ANDROID = "Android"
    const val WINDOWS = "Windows"
    const val MACOS = "macOS"
    const val LINUX = "Linux"
    const val IOS = "iOS"
    const val SOURCE = "源码"
    const val OTHER = "其他"

    /** 发布渠道；只在文件名有明确标记时区分，默认渠道不等于 F-Droid。 */
    const val CHANNEL_DEFAULT = "default"
    const val CHANNEL_RELEASE = "release"
    const val CHANNEL_FDROID = "fdroid"
    const val CHANNEL_GPLAY = "gplay"
    const val CHANNEL_HUAWEI = "huawei"
    const val CHANNEL_DEBUG = "debug"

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

    /** 从文件名粗分架构，只在标签明确时返回，不猜。 */
    fun abiOf(name: String): String? {
        val n = name.lowercase()
        return when {
            n.contains("arm64") || n.contains("aarch64") -> "arm64"
            n.contains("x86_64") || n.contains("x86-64") || n.contains("amd64") || hasToken(n, "x64") -> "x64"
            n.contains("arm32") || n.contains("armv7") || n.contains("armeabi") -> "armv7"
            n.contains("i386") || n.contains("i686") || n.contains("x86") || n.contains("win32") -> "x86"
            n.contains("universal") -> "通用"
            else -> null
        }
    }

    /** 从文件名粗分渠道；debug/fdroid/gplay/huawei 等标记优先于 release 通用词。 */
    fun channelOf(name: String): String {
        val n = name.lowercase()
        return when {
            n.contains("debug") -> CHANNEL_DEBUG
            n.contains("fdroid") || n.contains("f-droid") || n.contains("foss") -> CHANNEL_FDROID
            n.contains("google-play") || n.contains("google_play") || hasToken(n, "gplay") -> CHANNEL_GPLAY
            n.contains("huawei") || n.contains("appgallery") -> CHANNEL_HUAWEI
            n.contains("release") || n.contains("signed") || n.contains("stable") -> CHANNEL_RELEASE
            else -> CHANNEL_DEFAULT
        }
    }

    private fun hasToken(name: String, token: String): Boolean =
        Regex("(^|[^a-z0-9])${Regex.escape(token)}([^a-z0-9]|$)").containsMatchIn(name)

    fun group(assets: List<GitHubApi.ReleaseAsset>): List<Section> =
        assets.groupBy { kindOf(it.name) }
            .toList()
            .sortedBy { (label, _) -> order.indexOf(label).let { if (it < 0) order.size else it } }
            .map { (label, items) -> Section(label, items) }

    /** 版本里出现过的平台，按固定展示顺序排列，空列表不返回。 */
    fun platforms(assets: List<GitHubApi.ReleaseAsset>): List<String> {
        val present = assets.map { kindOf(it.name) }.toSet()
        return order.filter { it in present }
    }

    /**
     * 给本机 ABI 推荐资产：优先在 Android 文件里挑，没有 Android 文件时在全部文件里挑；
     * 只有一个 Android 文件且文件名没写 ABI（例如 app-release.apk）时也直接推荐。
     */
    fun recommendedNames(assets: List<GitHubApi.ReleaseAsset>, deviceAbis: List<String>): Set<String> {
        if (assets.isEmpty()) return emptySet()
        val android = assets.filter { kindOf(it.name) == ANDROID }
        val pool = android.ifEmpty { assets }
        val wanted = deviceAbis.map { it.lowercase() }.toSet()
        if (wanted.isEmpty()) return emptySet()
        if (android.size == 1 && abiOf(android[0].name) == null) return setOf(android[0].name)
        val matches = pool.filter { asset ->
            val abi = abiOf(asset.name)?.lowercase()
            abi != null && (abi in wanted || abi == "通用")
        }
        // 同 ABI 多个文件时把 .apk 放前面，其余保持原顺序
        return matches.sortedByDescending { it.name.lowercase().endsWith(".apk") }.map { it.name }.toSet()
    }
}
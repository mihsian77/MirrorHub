package com.mirrorhub.android

/** 商店首页主题里的单个种子应用：只保存显示名与 canonical GitHub owner/repo。 */
data class StoreSeed(
    val name: String,
    val repo: String,
)

/** 商店首页主题：按固定 GitHub 搜索条件映射，不掺推荐评分。 */
data class StoreTheme(
    val id: String,
    val title: String,
    val caption: String,
    val query: String,
    val seeds: List<StoreSeed>,
)

/**
 * 商店首页主题与种子应用。
 * 种子来自生态清单首批应用；主题的“更多”入口直接发起 GitHub 仓库搜索，
 * 搜索条件原样展示在首页，不做黑箱排序。
 */
object StoreCatalog {
    val themes: List<StoreTheme> = listOf(
        StoreTheme(
            id = "transfer",
            title = "本地传输与隐私",
            caption = "LAN TRANSFER / PRIVACY",
            query = "topic:file-transfer android in:name,description,readme",
            seeds = listOf(
                StoreSeed("LocalSend", "localsend/localsend"),
                StoreSeed("KDE Connect", "KDE/kdeconnect-android"),
                StoreSeed("Warpinator", "slowscript/warpinator-android"),
            ),
        ),
        StoreTheme(
            id = "tools",
            title = "终端与系统工具",
            caption = "TERMINAL / SYSTEM TOOLS",
            query = "topic:terminal android in:name,description,readme",
            seeds = listOf(
                StoreSeed("Termux", "termux/termux-app"),
                StoreSeed("Shizuku", "RikkaApps/Shizuku"),
                StoreSeed("LibChecker", "LibChecker/LibChecker"),
            ),
        ),
        StoreTheme(
            id = "files",
            title = "文件同步与下载",
            caption = "FILE SYNC / DOWNLOAD",
            query = "topic:file-sync android in:name,description,readme",
            seeds = listOf(
                StoreSeed("Syncthing-Fork", "researchxxl/syncthing-android"),
                StoreSeed("Material Files", "zhanghai/MaterialFiles"),
                StoreSeed("LibreTorrent", "proninyaroslav/libretorrent"),
            ),
        ),
        StoreTheme(
            id = "dev",
            title = "开发与安装管理",
            caption = "DEV / INSTALL MANAGER",
            query = "topic:package-manager android in:name,description,readme",
            seeds = listOf(
                StoreSeed("F-Droid", "f-droid/fdroidclient"),
                StoreSeed("Obtainium", "ImranR98/Obtainium"),
                StoreSeed("Droid-ify", "Droid-ify/client"),
            ),
        ),
    )

    val allSeeds: List<StoreSeed> = themes.flatMap { it.seeds }

    fun theme(id: String): StoreTheme? = themes.firstOrNull { it.id == id }

    private val qualifier = Regex(
        """(^|\s)(topic|in|language|license|stars|forks|size|pushed|created|updated|user|org|repo|is|sort|order):""",
        RegexOption.IGNORE_CASE,
    )

    /** 带 GitHub 搜索限定符的查询只走仓库搜索，不再拿同一串去搜用户/组织。 */
    fun isRepoOnlyQuery(raw: String): Boolean = qualifier.containsMatchIn(raw.trim())
}
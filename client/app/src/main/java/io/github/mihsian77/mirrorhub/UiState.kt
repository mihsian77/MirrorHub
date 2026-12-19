package io.github.mihsian77.mirrorhub

/**
 * 界面状态与列表模型。
 * 单独放一个文件，不碰 Android API，桌面端预览可以直接编译同一份代码。
 */

const val TAB_HOME = 0
const val TAB_DOWNLOADS = 1
const val TAB_FAVORITES = 2
const val TAB_NODES = 3

data class NodeRow(
    val id: String,
    val url: String,
    val urlTemplate: String? = null,
    val latencyMs: Int? = null,
    val capabilities: List<String> = emptyList(),
    val ok: Boolean? = null,
    val error: String? = null,
    /** 快照里的延迟，和本机实测分开存，切换排序时能对上 */
    val poolLatencyMs: Int? = null,
)

data class HistoryRow(
    val title: String,
    val url: String,
    val file: String,
    val bytes: Long,
    val nodeId: String?,
    val at: Long,
)

/** 下载目录里的一个真实文件，文件管理页按 category 分组显示。 */
data class FileRow(
    val name: String,
    val path: String,
    val bytes: Long,
    val at: Long,
    val category: String,
    /** 相对安装目录的路径，给用户看«文件到底在哪» */
    val shownPath: String = "",
)

data class AuthorView(
    val name: String,
    val loading: Boolean = false,
    val repos: List<GitHubApi.RepoItem> = emptyList(),
    val error: String? = null,
    val truncated: Boolean = false,
)

/** 一个项目的仓库页：完整版本表（Release + 只有 tag 的版本），点资产直接下载。 */
data class RepoView(
    val fullName: String,
    val loading: Boolean = false,
    val info: GitHubApi.RepoInfo? = null,
    val versions: List<GitHubApi.VersionEntry> = emptyList(),
    val versionsTruncated: Boolean = false,
    val error: String? = null,
)

data class UiState(
    val tab: Int = TAB_HOME,
    val input: String = "",
    val nodes: List<NodeRow> = emptyList(),
    val poolTotal: Int = 0,
    val dataUpdatedAt: Long? = null,
    val dataStale: Boolean = false,
    val refreshing: Boolean = false,
    val probing: Boolean = false,
    val probeTotal: Int = 0,
    /** 节点列表筛选：all / ok / fail / untested */
    val nodeFilter: String = "all",
    /** 能力筛选：null = 全部 */
    val nodeCap: String? = null,
    val nodeQuery: String = "",
    val probeDone: Int = 0,
    val lastProbeAt: Long? = null,
    /** 节点排序：local = 本机实测延迟，snapshot = 快照延迟 */
    val nodeSort: String = "local",
    val downloading: Boolean = false,
    val downloadName: String? = null,
    val progressBytes: Long = 0,
    val totalBytes: Long? = null,
    val speedBytes: Long = 0,
    val lastMessage: String? = null,
    val error: String? = null,
    val msgSeq: Long = 0,
    val history: List<HistoryRow> = emptyList(),
    val files: List<FileRow> = emptyList(),
    val fileFilter: String? = null,
    /** 自定义导出目录：null 表示没选，只留在应用私有目录 */
    val exportDirName: String? = null,
    val exportAuto: Boolean = true,
    /** 每次 +1 让宿主 Activity 去拉系统目录选择器，界面层不直接依赖 Activity */
    val pickDirSeq: Long = 0,
    /** 每次 +1 让宿主 Activity 去拉「另存为」，配合 saveAsPath */
    val saveAsSeq: Long = 0,
    val saveAsPath: String? = null,
    val favInput: String = "",
    val favorites: List<Favorite> = emptyList(),
    val favChecking: Boolean = false,
    val favMessage: String? = null,
    val tokenInput: String = "",
    val tokenSaved: Boolean = false,
    val repoQuery: String = "",
    /** 作者页列表过滤：all / origin / fork */
    val authorKind: String = "all",
    val repoKind: String = VersionFilter.ALL,
    val authorView: AuthorView? = null,
    val repoView: RepoView? = null,
)

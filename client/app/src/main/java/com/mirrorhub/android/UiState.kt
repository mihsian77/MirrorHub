package com.mirrorhub.android

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 界面状态与列表模型。
 * 单独放一个文件，不碰 Android API，桌面端预览可以直接编译同一份代码。
 */

const val TAB_HOME = 0
const val TAB_DOWNLOADS = 1
const val TAB_FAVORITES = 2
const val TAB_NODES = 3
const val TAB_APPS = 4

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
    /** 512 KB 吞吐测试结果（字节/秒），没测或失败为 null */
    val speedBytesPerSec: Long? = null,
    /** 本机最近一次测速时间 */
    val measuredAt: Long? = null,
    /** 延迟通过但吞吐测试失败的原因 */
    val speedError: String? = null,
    /** 服务端快照给的注册域（用于同域去重和展示） */
    val apex: String = "",
    /** 服务端固定样本 Range 校验结论：true 通过，false 异常，null 未测/旧快照缺字段 */
    val rangeOk: Boolean? = null,
    val rangeError: String? = null,
    val releaseRangeOk: Boolean? = null,
    val releaseRangeError: String? = null,
)

/** 本机测速结论的统一入口：排序、首选项和详情展示共用，避免各处漏传 speedError。 */
fun NodeRow.probeRank(): ProbeRank = ProbeRank(ok, latencyMs, speedBytesPerSec, speedError)

/**
 * 节点排序分档：本机通了且分段正常的在最前；本机通了但不支持分段/吞吐异常次之；
 * 未测的按服务端 range_ok（true 优先、false 靠后）；本机失败或服务端明确分段异常的沉底。
 */
fun NodeRow.sortTier(): Int {
    if (ok == false) return 4
    if (ok == true) {
        return when {
            speedError == null && rangeOk != false -> 0
            (speedError == null || speedError == "speed_bad_status") && rangeOk != false -> 1
            else -> 3
        }
    }
    return when (rangeOk) {
        true -> 1
        false -> 3
        else -> 2
    }
}

/** 首选节点必须本机实测通过且没有分段/吞吐异常；全都有异常时退回本机通过的延迟最优。 */
fun NodeRow.isCleanPreferred(): Boolean =
    ok == true && latencyMs != null && speedError == null && rangeOk != false

/** 节点页兜底生成下载候选时把服务端分段字段一起带上，别在回退路径丢掉。 */
fun NodeRow.toCandidate(): Candidate = Candidate(
    id, url, urlTemplate, latencyMs, capabilities,
    apex = apex, rangeOk = rangeOk, rangeError = rangeError,
    releaseRangeOk = releaseRangeOk, releaseRangeError = releaseRangeError,
)

/** 后台刷新任务在本机的登记与运行状态，用来排查 JobScheduler 是否真的挂上。 */
data class RefreshStatus(
    val registered: Boolean? = null,
    val scheduledAt: Long? = null,
    val nextAt: Long? = null,
    val lastRunAt: Long? = null,
    val lastResult: String? = null,
    val error: String? = null,
)

internal const val KIND_GITHUB = "github"
internal const val KIND_DIRECT = "direct"

/** 直链预览探测状态：URL 只用于判断是否对应当前输入，界面只显示 host/文件名/大小/续传。 */
data class DirectPreview(
    val url: String = "",
    val loading: Boolean = false,
    val probe: DirectProbe? = null,
    val errorCode: String? = null,
)

/** 下载队列里的一项：只留排队、进行中、暂停的任务，完成和失败进历史记录。 */
data class DownloadTask(
    val id: Long,
    val url: String,
    val title: String,
    /** github / direct；旧队列没有该字段时按 URL 解析补 */
    val kind: String = KIND_GITHUB,
    /** Release 资产的发布摘要；普通链接为 null */
    val expectedSha256: String? = null,
    /** queued / running / paused */
    val status: String = "queued",
    val progressBytes: Long = 0,
    val totalBytes: Long? = null,
    val speedBytes: Long = 0,
    val nodeId: String? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Release 资产列表给出的文件大小，用来下载前做空间预检；未知为 null */
    val expectedBytes: Long? = null,
    /** 入队时预留的正式文件路径，重启/续传/移出队列都用同一路径找 .part */
    val targetPath: String? = null,
    /** 因切到移动网络被暂停：连回 Wi-Fi（或关闭仅 Wi-Fi）后自动排队续传 */
    val pausedByWifi: Boolean = false,
    /** 非空表示这是这个包名的应用更新包，下载完成后要先做候选 APK 校验再拉起安装器 */
    val appUpdatePackage: String? = null,
)

/** 设置页「本机数据」的统计快照；字节数按占用估算，清理后重算。 */
data class DataStats(
    val downloadFiles: Int = 0,
    val downloadBytes: Long = 0,
    val orphanParts: Int = 0,
    val orphanBytes: Long = 0,
    val translationCount: Int = 0,
    val translationBytes: Long = 0,
    val probeCount: Int = 0,
    val probeBytes: Long = 0,
    val searchCount: Int = 0,
    val searchBytes: Long = 0,
    val failedCount: Int = 0,
    val failedBytes: Long = 0,
)

/** 首页/收藏共用的搜索结果状态。 */
const val SEARCH_SORT_BEST = "best"
const val SEARCH_SORT_STARS = "stars"
const val SEARCH_SORT_UPDATED = "updated"

data class HistoryRow(
    val title: String,
    val url: String,
    val file: String,
    val bytes: Long,
    val nodeId: String?,
    val at: Long,
    /** 旧记录没有这个字段时按完成处理，兼容升级上来的历史 */
    val ok: Boolean = true,
    val error: String? = null,
    /** 下载完成时对本地文件实算的 SHA-256 */
    val sha256: String? = null,
    /** GitHub Release 给出的 sha256 摘要，可能没有 */
    val expectedSha256: String? = null,
    /** 本次下载过程中失败的节点及原因（按尝试顺序），成功记录也保留，供下载路线展示 */
    val route: List<String> = emptyList(),
)

private val ReceiptTimeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    .withZone(ZoneId.systemDefault())

/** 文件页和首页共用的摘要对照结论。 */
fun HistoryRow.digestStatus(): String = when {
    sha256.isNullOrBlank() -> "未计算"
    expectedSha256.isNullOrBlank() -> "未对照发布摘要"
    sha256.equals(expectedSha256, ignoreCase = true) -> "已对照 GitHub 发布摘要"
    else -> "与 GitHub 发布摘要不一致"
}

/** 可复制、可分享的下载凭证：来源、节点、大小、时间与摘要一目了然。 */
fun HistoryRow.receiptText(): String {
    val time = runCatching { ReceiptTimeFormat.format(Instant.ofEpochMilli(at)) }.getOrElse { at.toString() }
    return buildString {
        appendLine("MirrorHub 下载凭证")
        appendLine("文件：$title")
        appendLine("大小：$bytes 字节")
        val shownNode = DownloadFailure.nodeDisplayName(nodeId)
        val direct = runCatching { GitHubUrl.parse(url).kind }.getOrNull() == GitHubUrl.Kind.DIRECT
        val source = if (direct) DirectLink.displaySource(url) else url
        appendLine("来源：$source")
        if (route.isEmpty()) {
            appendLine("节点：$shownNode")
            appendLine(if (direct) "下载路线：$shownNode" else "下载路线：$shownNode（首次命中）")
        } else {
            appendLine("节点：$shownNode")
            appendLine("下载路线：")
            route.forEachIndexed { index, err ->
                appendLine("  ${index + 1}. ${DownloadFailure.routeLabel(err)}")
            }
            appendLine("  ${route.size + 1}. $shownNode（成功）")
        }
        appendLine("完成时间：$time")
        appendLine("SHA-256：${sha256 ?: "未计算"}")
        appendLine("发布摘要：" + if (direct) "无（源站直链）" else digestStatus())
        expectedSha256?.takeIf { !sha256.isNullOrBlank() }?.let { appendLine("GitHub 摘要：$it") }
        append("本地路径：$file")
    }
}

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

/** 自动复制到自定义目录失败的文件，留在文件页提供重试和移除。 */
data class ExportFailure(
    val name: String,
    val path: String,
    val message: String,
    val at: Long,
)

data class AuthorView(
    val name: String,
    val loading: Boolean = false,
    val profile: GitHubApi.UserProfile? = null,
    val repos: List<GitHubApi.RepoItem> = emptyList(),
    val error: String? = null,
    val truncated: Boolean = false,
    val loadingMore: Boolean = false,
    val nextPage: Int = 1,
    val loadMoreError: String? = null,
)

/** 文件页「检查安装包」的当前结果；只读本地 APK，不联网。 */
data class ApkInspectUi(
    val path: String,
    val fileName: String,
    val loading: Boolean = false,
    val info: ApkInfo? = null,
    val error: String? = null,
    val repoFullName: String? = null,
)

/** 一个项目的仓库页：完整版本表（Release + 只有 tag 的版本），点资产直接下载。 */
data class RepoView(
    val fullName: String,
    val loading: Boolean = false,
    val info: GitHubApi.RepoInfo? = null,
    val versions: List<GitHubApi.VersionEntry> = emptyList(),
    val versionsTruncated: Boolean = false,
    val error: String? = null,
    /** 命中了私有仓库：不展示元信息、版本和下载入口。 */
    val privateBlocked: Boolean = false,
    /** 命中了仓库范围策略：不请求仓库资料、版本和下载入口。 */
    val policyBlocked: Boolean = false,
    /** README 原文（Markdown），按需拉取后在仓库页原生渲染；null 表示没有或没拉到 */
    val readme: String? = null,
    val loadingMore: Boolean = false,
    val releaseNextPage: Int = 1,
    val releaseHasMore: Boolean = false,
    val tagNextPage: Int = 1,
    val tagHasMore: Boolean = false,
    val tagRefs: List<GitHubApi.TagRef> = emptyList(),
    val loadMoreError: String? = null,
)

/** 本地登记的应用：经 MirrorHub 安装、从仓库页登记或手动扫描桌面应用得到。 */
data class InstalledAppEntry(
    val packageName: String,
    val label: String = "",
    val versionName: String = "",
    val versionCode: Long = 0,
    val signerSha256: String? = null,
    val signerCount: Int = 1,
    val repoFullName: String? = null,
    /** mirrorhub / repo / scan */
    val source: String = "scan",
    /** true = 系统里查到；false = 未查到；null = 待确认 */
    val installed: Boolean? = null,
    val localApkPath: String? = null,
    val skippedTag: String? = null,
    val addedAt: Long = 0,
    val verifiedAt: Long? = null,
)

/** 一个登记应用的最近一次更新检查/候选校验状态。 */
data class AppUpdateUi(
    val packageName: String,
    val checking: Boolean = false,
    val candidate: AppUpdatePolicy.UpdateCandidate? = null,
    val hasUpdate: Boolean = false,
    val skipped: Boolean = false,
    val lastCheckedAt: Long? = null,
    val error: String? = null,
    val message: String? = null,
    /** 已完成包名/版本/签名校验，等待系统安装器确认的本地 APK 路径 */
    val verifiedPath: String? = null,
    val verifiedNote: String? = null,
)

data class UiState(
    val tab: Int = TAB_HOME,
    val input: String = "",
    /** 非 GitHub HTTP(S) 直链的探测预览 */
    val directPreview: DirectPreview = DirectPreview(),
    /** 点开始下载后正在探测源站，避免重复点击 */
    val directPreparing: Boolean = false,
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
    /** 节点排序：local = 本机延迟，speed = 下载速度，score = 综合推荐，snapshot = 快照延迟 */
    val nodeSort: String = "score",
    /** 后台刷新任务状态（JobScheduler 登记 / 上次 / 下次） */
    val refreshStatus: RefreshStatus = RefreshStatus(),
    val downloading: Boolean = false,
    val downloadName: String? = null,
    val progressBytes: Long = 0,
    val totalBytes: Long? = null,
    val speedBytes: Long = 0,
    /** 当前下载正在尝试的节点 id；还没连上为 null */
    val activeNodeId: String? = null,
    /** 当前运行中的队列任务 id */
    val activeTaskId: Long? = null,
    val downloadQueue: List<DownloadTask> = emptyList(),
    val lastMessage: String? = null,
    val error: String? = null,
    val msgSeq: Long = 0,
    val history: List<HistoryRow> = emptyList(),
    val files: List<FileRow> = emptyList(),
    val fileFilter: String? = null,
    val fileQuery: String = "",
    /** 文件排序：time / name / size */
    val fileSort: String = "time",
    /** 本机 ABI（arm64 / x64 / armv7 / x86），用于给 Release 资产打推荐标记 */
    val deviceAbis: List<String> = emptyList(),
    /** 仓库页资产平台筛选：null = 全部 */
    val repoAssetPlatform: String? = null,
    /** 首页搜索：输入非完整链接时按作者 / 项目名模糊搜索 */
    val searchQuery: String = "",
    val searchTab: String = "repos",
    val searching: Boolean = false,
    val searchActive: Boolean = false,
    val searchRepos: List<GitHubApi.RepoItem> = emptyList(),
    val searchUsers: List<GitHubApi.UserProfile> = emptyList(),
    val searchReposPage: Int = 1,
    val searchUsersPage: Int = 1,
    val searchReposHasMore: Boolean = false,
    val searchUsersHasMore: Boolean = false,
    val searchLoadingMore: Boolean = false,
    val searchError: String? = null,
    val searchLanguage: String? = null,
    val searchSort: String = SEARCH_SORT_BEST,
    val recentSearches: List<String> = emptyList(),
    /** 自定义导出目录：null 表示没选，只留在应用私有目录 */
    val exportDirName: String? = null,
    val exportAuto: Boolean = true,
    /** 单节点多连接 Range 分块数：2 / 4 / 8，默认 4，新任务生效 */
    val connections: Int = 4,
    /** 仅 Wi-Fi/以太网下载：切到移动网络时暂停当前任务，连回 Wi-Fi 自动继续 */
    val wifiOnly: Boolean = false,
    /** 省流测速：只验证 64B 延迟内容，不下载 512KB 吞吐样本 */
    val probeLowData: Boolean = false,
    /** 已开启仅 Wi-Fi 但当前网络不是 Wi-Fi，队列在等网络 */
    val wifiWaiting: Boolean = false,
    /** 每次 +1 让宿主 Activity 去拉系统目录选择器，界面层不直接依赖 Activity */
    val pickDirSeq: Long = 0,
    /** 自动复制失败清单：默认复制不出声，失败后集中列在文件页，可单个重试或移除 */
    val exportFailures: List<ExportFailure> = emptyList(),
    /** 每次 +1 让宿主 Activity 去拉「另存为」，配合 saveAsPath */
    val saveAsSeq: Long = 0,
    val saveAsPath: String? = null,
    val favInput: String = "",
    val favorites: List<Favorite> = emptyList(),
    val favChecking: Boolean = false,
    val favMessage: String? = null,
    /** 本地合集页叠在首页上，不新增底栏；合集只保存在本机 */
    val collectionsOpen: Boolean = false,
    val collections: List<LocalCollection> = emptyList(),
    val tokenInput: String = "",
    val tokenSaved: Boolean = false,
    val tokenChecking: Boolean = false,
    val tokenCheck: GitHubApi.TokenCheck? = null,
    /** GitHub 原生登录：none=未登录、pat=手动 token、oauth=GitHub 设备码授权登录 */
    val githubAuthMode: String = "none",
    val githubLogin: String? = null,
    val loginOpen: Boolean = false,
    val loginBusy: Boolean = false,
    /** 已打开 GitHub 验证页，正在轮询等待用户完成设备码授权 */
    val loginWaiting: Boolean = false,
    val loginAuthUrl: String? = null,
    /** Device Flow 显示给用户的一次性验证码，如 ABCD-1234 */
    val loginCode: String? = null,
    val loginExpiresAt: Long = 0L,
    val loginError: String? = null,
    val starred: List<GitHubApi.RepoItem> = emptyList(),
    val starredLoaded: Boolean = false,
    val starredLoading: Boolean = false,
    val starredTruncated: Boolean = false,
    val starredError: String? = null,
    val starStates: Map<String, Boolean> = emptyMap(),
    val starPending: Set<String> = emptySet(),
    val repoQuery: String = "",
    /** 作者页列表过滤：all / origin / fork */
    val authorKind: String = "all",
    val repoKind: String = VersionFilter.ALL,
    val authorView: AuthorView? = null,
    val repoView: RepoView? = null,
    /** 当前正在查看的本地 APK 解析结果（文件页弹窗） */
    val apkInspect: ApkInspectUi? = null,
    /** 已登记应用（应用页）与最近一次更新检查结果 */
    val apps: List<InstalledAppEntry> = emptyList(),
    val appUpdates: Map<String, AppUpdateUi> = emptyMap(),
    val appsChecking: Boolean = false,
    val appsScanning: Boolean = false,
    val appsLastCheckedAt: Long? = null,
    /** 按 owner/repo 缓存的 APK 身份信息；检查过本地 APK 后回填仓库页应用详情 */
    val apkCache: Map<String, ApkInfo> = emptyMap(),
    /** 作者页是叠在仓库页上还是首页/列表上；作者页打开仓库时不置位，返回能回到作者页 */
    val authorOnTop: Boolean = false,
    val translations: Map<String, String> = emptyMap(),
    val translating: Set<String> = emptySet(),
    val translateErrors: Map<String, String> = emptyMap(),
    /** 设置 / 关于页叠加在首页之上，不新增底栏 */
    val settingsOpen: Boolean = false,
    /** 设置页内部页签：about / data */
    val settingsTab: String = "about",
    val dataStats: DataStats = DataStats(),
    val diagnosticsText: String = "",
    val appVersion: String = "",
    val appVersionCode: Long = 0,
    val androidApi: Int = 0,
    /** 应用内更新检查状态 */
    val updateChecking: Boolean = false,
    val updateInfo: GitHubApi.AppUpdate? = null,
    val updateError: String? = null,
    val updateAvailable: Boolean = false,
    val updateLastCheckedAt: Long? = null,
    val updateLastAttemptAt: Long? = null,
    val updateLastResult: String? = null,
    val updateLastError: String? = null,
    /** 反馈与节点提交表单 */
    val feedbackRelayUrls: List<String> = emptyList(),
    val feedbackConfigLoaded: Boolean = false,
    val feedbackConfigLoading: Boolean = false,
    val feedbackKind: String = Feedback.KIND_BUG,
    val feedbackTitle: String = "",
    val feedbackContent: String = "",
    val feedbackNodeUrl: String = "",
    val feedbackContact: String = "",
    val feedbackPendingSubmit: Boolean = false,
    val feedbackSending: Boolean = false,
    val feedbackSubmitted: Boolean = false,
    val feedbackError: String? = null,
)

/** 星标状态统一按小写 owner/repo 做 key。 */
fun starKey(fullName: String): String = fullName.trim().lowercase()

/** 简介、仓库描述、Release Notes 是否需要露翻译入口；短英文标签（MIT、APK）不凑热闹。 */
fun looksEnglish(text: String): Boolean {
    val s = text.trim()
    if (s.length < 8) return false
    var latin = 0
    var cjk = 0
    for (c in s) {
        when {
            c in 'A'..'Z' || c in 'a'..'z' -> latin++
            c in '\u4e00'..'\u9fff' -> cjk++
        }
    }
    return latin >= 8 && (cjk == 0 || latin > cjk * 3)
}

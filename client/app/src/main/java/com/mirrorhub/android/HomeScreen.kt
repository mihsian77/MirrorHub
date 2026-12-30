package com.mirrorhub.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


// ---------- 首页 ----------

@Composable
internal fun HomeScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val parsed = remember(state.input) { runCatching { GitHubUrl.parse(state.input) }.getOrNull() }
        ?.takeIf { it.kind != GitHubUrl.Kind.UNKNOWN }
    val directUrl = parsed?.takeIf { it.kind == GitHubUrl.Kind.DIRECT }?.original
    LaunchedEffect(directUrl) {
        if (directUrl != null) vm.probeDirectLink(directUrl)
    }

    LaunchedEffect(state.downloading) {
        // 下载一开始就收起输入法，别让键盘盖住下面的进度和取消按钮
        if (state.downloading) keyboard?.hide()
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            LedgerScreenHeading("开源商店", 1, "GITHUB · RELEASE · APK → 本机校验安装", footer = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "无账号 · 不收集 · 本机校验安装",
                        modifier = Modifier.weight(1f),
                        color = p.muted,
                        fontSize = 10.sp,
                    )
                    LedgerLink("设置 / 关于", onClick = vm::openSettings)
                }
            })
        }
        item { HomeHealthBar(state, vm) }
        if (state.updateAvailable) {
            state.updateInfo?.let { update ->
                item { Spacer(Modifier.height(8.dp)) }
                item { UpdateBannerCard(update, state, vm) }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
        item {
            LedgerSectionLabel(
                index = "01",
                title = "搜索开源项目 / 粘贴链接",
                action = "粘贴",
                onAction = {
                    val text = clipboard.getText()?.text?.trim().orEmpty()
                    if (text.isNotEmpty()) vm.onInputChange(text) else vm.message("剪贴板里没有文字")
                },
            )
        }
        item { LinkCardContent(state, vm, parsed) }
        if (state.searchActive) {
            item { Spacer(Modifier.height(4.dp)) }
            item { SearchSection(state, vm) }
        }
        item { Spacer(Modifier.height(10.dp)) }

        if (state.downloading) {
            val total = state.totalBytes
            val fraction = if (total != null && total > 0) {
                (state.progressBytes.toFloat() / total).coerceIn(0f, 1f)
            } else null
            item {
                LedgerSectionLabel(
                    index = "02",
                    title = "当前路径",
                    action = if (fraction != null) "传输中 · ${(fraction * 100).toInt()}%" else "传输中",
                    actionColor = p.green,
                )
            }
            item { ProgressLedgerCard(state, vm, showFilename = false) }
            item { Spacer(Modifier.height(10.dp)) }
        }

        storeHomeSections(state, vm, startIndex = if (state.downloading) 3 else 2)

        item {
            LedgerSectionLabel(
                index = if (state.downloading) "08" else "07",
                title = "最近下载",
                action = if (state.history.isNotEmpty()) "全部 →" else null,
                onAction = if (state.history.isNotEmpty()) ({ vm.selectTab(TAB_DOWNLOADS) }) else null,
            )
        }
        if (state.history.isEmpty()) {
            item {
                LedgerEmpty(
                    "还没有下载记录",
                    "把 Release、raw、blob 或 HTTP(S) 直链贴到上面，GitHub 下载节点坏了会自动换下一个",
                )
            }
        } else {
            val recent = state.history.take(3)
            itemsIndexed(recent) { index, row ->
                RecentRow(index, row, vm)
                if (index < recent.lastIndex) LedgerDivider()
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                "节点测速会逐个请求节点池，按本机延迟排好序；下载时优先用排行靠前的节点，跟上面这条链接无关。",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
        item {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LedgerLink("反馈 / 提交节点 ↗", onClick = vm::openFeedback)
                LedgerLink("设置 / 关于", color = p.muted, onClick = vm::openSettings)
            }
        }
    }
}

@Composable
internal fun UpdateBannerCard(update: GitHubApi.AppUpdate, state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val version = GitHubApi.normalizeVersion(update.version)
    val digestReady = UpdatePolicy.canAutoInstall(update)
    val downloading = state.downloading && state.downloadQueue.any { it.url == update.downloadUrl && it.status == "running" }
    LedgerCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("发现新版本 v$version", color = p.blue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${update.assetName} · ${fmtBytes(update.assetSize)}" +
                        if (digestReady) " · 带 SHA-256 摘要" else " · 无发布摘要",
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
            }
            LedgerLink("详情", color = p.muted, onClick = vm::openSettingsAbout)
        }
        Spacer(Modifier.height(6.dp))
        LedgerButton(
            text = when {
                !digestReady -> "发布页缺少 SHA-256 摘要"
                downloading -> "更新包下载中…"
                else -> "加速下载并安装"
            },
            onClick = vm::downloadAppUpdate,
            enabled = digestReady && !downloading,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            if (digestReady) "走当前镜像节点和下载队列，完成后核对 SHA-256 并拉起系统安装器。"
            else "缺少发布摘要时不自动下载安装；请手动下载并核对摘要。",
            color = p.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
internal fun HomeHealthBar(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val ok = state.nodes.filter { it.ok == true }
    val latencies = ok.mapNotNull { it.latencyMs }
    val avgLatency = if (latencies.isNotEmpty()) latencies.average().toLong() else null
    val speeds = ok.mapNotNull { it.speedBytesPerSec }.filter { it > 0 }
    val avgSpeed = if (speeds.isNotEmpty()) speeds.average().toLong() else null
    val rangeOkCount = state.nodes.count { it.rangeOk == true }
    val rangeKnownCount = state.nodes.count { it.rangeOk != null }
    val rs = state.refreshStatus
    LedgerCard(onClick = { vm.selectTab(TAB_NODES) }) {
        Row(Modifier.fillMaxWidth()) {
            HealthStat("在线节点", "${ok.size}/${state.nodes.size}", if (ok.isNotEmpty()) p.green else p.muted, Modifier.weight(1f))
            HealthStat("平均延迟", avgLatency?.let { "${it} ms" } ?: "—", p.text, Modifier.weight(1f))
            HealthStat("平均速度", avgSpeed?.let { fmtSpeed(it) } ?: "—", p.text, Modifier.weight(1f))
            HealthStat("快照", state.dataUpdatedAt?.let { fmtTime(it) } ?: "未刷新", if (state.dataStale) p.red else p.muted, Modifier.weight(1.25f))
        }
        Text(
            buildString {
                append("本机测速 ${state.lastProbeAt?.let { fmtTime(it) } ?: "未测"}")
                if (rangeKnownCount > 0) append(" · 分段支持 $rangeOkCount/$rangeKnownCount")
                append(" · ")
                when {
                    rs.registered == true -> {
                        append("后台刷新已登记")
                        rs.nextAt?.let { append(" · 下次 ${fmtTime(it)}") }
                    }
                    rs.registered == false -> append("后台刷新未登记")
                    else -> append("后台刷新状态待同步")
                }
                if (rs.registered == false && !rs.error.isNullOrBlank()) append("：${rs.error}")
            },
            color = if (rs.registered == false) p.red else p.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun HealthStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val p = LocalLedger.current
    Column(modifier) {
        Text(label, color = p.muted, fontSize = 9.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = color, fontFamily = LedgerMono, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun LinkCardContent(state: UiState, vm: MainViewModel, parsed: GitHubUrl?) {
    val p = LocalLedger.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LedgerCard {
        LedgerTextField(
            value = state.input,
            onValueChange = vm::onInputChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = "搜应用名、owner/repo，或粘贴 GitHub / HTTP(S) 链接",
            mono = true,
            singleLine = false,
            maxLines = 3,
        )
        val isDirect = parsed?.kind == GitHubUrl.Kind.DIRECT
        val unsupported = parsed?.kind == GitHubUrl.Kind.UNSUPPORTED
        val preview = state.directPreview.takeIf { it.url == parsed?.original }
        val previewProbe = preview?.probe
        val previewBlocked = preview?.errorCode == DirectFailure.HTML_PAGE || preview?.errorCode == DirectFailure.BLOCKED_HOST
        val blockedByPolicy = parsed != null && RepoAccessPolicy.isBlockedTarget(parsed)
        if (parsed != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("识别", color = p.muted, fontSize = 10.sp)
                Spacer(Modifier.width(6.dp))
                Text(
                    kindLabel(parsed.kind),
                    color = if (unsupported) p.red else p.blue,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                )
                val tail = if (isDirect) {
                    listOfNotNull(
                        repoOfUrl(parsed).takeIf { it.isNotBlank() },
                        (previewProbe?.fileName ?: parsed.fileName)?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                } else {
                    listOfNotNull(
                        repoOfUrl(parsed).takeIf { it.isNotBlank() },
                        parsed.ref?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                }
                if (tail.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tail,
                        color = p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (blockedByPolicy) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "${RepoAccessPolicy.BLOCKED_MESSAGE}，可在 GitHub 页面查看",
                    color = p.red,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
            if (isDirect) {
                Spacer(Modifier.height(4.dp))
                when {
                    preview?.loading == true -> Text(
                        "正在探测源站大小与续传能力…",
                        color = p.muted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                    preview?.errorCode != null -> Text(
                        DirectFailure.message(preview.errorCode),
                        color = p.red,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                    previewProbe != null -> Text(
                        buildString {
                            append("大小 ")
                            append(previewProbe.size?.let { fmtBytes(it) } ?: "未知")
                            append(" · ")
                            append(if (previewProbe.acceptRanges) "支持续传" else "不支持续传，暂停后继续会重新下载")
                            append(" · 只连源站，不走镜像")
                        },
                        color = p.muted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                    else -> Text(
                        "只连源站，不走镜像；开始前会先探测文件大小与续传能力",
                        color = p.muted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                }
            }
        } else if (state.input.isNotBlank()) {
            Text(
                "不是完整链接：点下面按钮搜索开源项目或用户/组织，或粘贴 Release、raw、仓库地址或 HTTP(S) 文件直链",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LedgerButton(
                text = when {
                    unsupported -> "链接暂不支持"
                    blockedByPolicy -> "仓库未开放"
                    isDirect && (state.directPreparing || preview?.loading == true) -> "探测源站中…"
                    isDirect && previewBlocked -> "不是可下载的直链"
                    parsed != null -> if (state.downloading) "加入下载队列 →" else "开始下载 →"
                    state.searching -> "搜索中…"
                    else -> "搜索开源项目"
                },
                onClick = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    if (parsed != null && !unsupported && !blockedByPolicy) vm.download()
                    else if (parsed == null) vm.search()
                },
                enabled = state.input.isNotBlank() && !state.searching && !state.directPreparing &&
                    !unsupported && !blockedByPolicy && !(isDirect && (preview?.loading == true || previewBlocked)),
                modifier = Modifier.weight(0.52f),
            )
            Box(
                modifier = Modifier.weight(0.48f).padding(start = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                LedgerLink(
                    when {
                        state.probing -> "停止测速"
                        state.refreshing -> "刷新中…"
                        else -> "节点测速"
                    },
                    color = if (state.probing) p.red else p.blue,
                    enabled = state.probing || !state.refreshing,
                    onClick = { if (state.probing) vm.cancelProbe() else vm.probe() },
                )
            }
        }
        Text(
            if (state.probeLowData) "省流测速开启：只校验 64 字节内容确认节点真能代理，不下载 512KB 样本；可在节点页切换"
            else "测速先校验 64 字节内容确认节点真能代理，再读 512 KB Range 样本算下载速度；只用于本机挑选和排序节点，不代表宽带测速",
            color = p.muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        if (state.recentSearches.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Text("最近", color = p.muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp)) }
                items(state.recentSearches) { q ->
                    LedgerChip(q, state.searchActive && state.searchQuery == q) {
                        vm.onInputChange(q)
                        vm.search(q)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchSection(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val repoOnly = StoreCatalog.isRepoOnlyQuery(state.searchQuery)
    val activeTab = if (repoOnly) "repos" else state.searchTab
    val languages = state.searchRepos.mapNotNull { it.language }.filter { it.isNotBlank() }.distinct().take(8)
    val filteredRepos = state.searchRepos
        .filter { state.searchLanguage == null || it.language == state.searchLanguage }
        .let { list ->
            when (state.searchSort) {
                SEARCH_SORT_STARS -> list.sortedByDescending { it.stars }
                SEARCH_SORT_UPDATED -> list.sortedByDescending { it.pushedAt ?: "" }
                else -> list
            }
        }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "搜索「${state.searchQuery}」",
                modifier = Modifier.weight(1f),
                color = p.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LedgerLink("清除", color = p.muted, onClick = vm::clearSearch)
        }
        Spacer(Modifier.height(4.dp))
        Text("只显示公开仓库；私有仓库不会出现在搜索结果里", color = p.muted, fontSize = 10.sp, lineHeight = 14.sp)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LedgerChip("仓库 ${state.searchRepos.size}", activeTab == "repos") { vm.setSearchTab("repos") }
            if (!repoOnly) {
                LedgerChip("用户/组织 ${state.searchUsers.size}", activeTab == "users") { vm.setSearchTab("users") }
            }
        }
        if (state.searching) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), color = p.text, strokeWidth = 2.dp)
                Text(if (repoOnly) "正在搜索仓库…" else "正在搜索仓库、用户和组织…", color = p.muted, fontSize = 11.sp)
            }
        }
        state.searchError?.let { err ->
            Spacer(Modifier.height(8.dp))
            Text(err, color = p.red, fontSize = 11.sp, lineHeight = 16.sp)
        }
        if (!state.searching && activeTab == "repos") {
            if (languages.size > 1) {
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { LedgerChip("全部语言", state.searchLanguage == null) { vm.setSearchLanguage(null) } }
                    items(languages) { lang ->
                        LedgerChip(lang, state.searchLanguage == lang) { vm.setSearchLanguage(lang) }
                    }
                }
            }
            if (state.searchRepos.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SortCell("相关度", state.searchSort == SEARCH_SORT_BEST) { vm.setSearchSort(SEARCH_SORT_BEST) }
                    SortCell("星标", state.searchSort == SEARCH_SORT_STARS) { vm.setSearchSort(SEARCH_SORT_STARS) }
                    SortCell("最近更新", state.searchSort == SEARCH_SORT_UPDATED) { vm.setSearchSort(SEARCH_SORT_UPDATED) }
                }
            }
            if (!state.searching && state.searchError == null && state.searchRepos.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(if (repoOnly) "没搜到匹配的仓库，换个主题或直接点开种子应用" else "没搜到匹配的仓库，换个项目名或查看用户/组织页", color = p.muted, fontSize = 11.sp)
            }
            filteredRepos.forEachIndexed { index, repo ->
                RepoRow(
                    index = index,
                    repo = repo,
                    state = state,
                    vm = vm,
                    showDivider = index < filteredRepos.lastIndex,
                    onClick = { vm.openRepo(repo.fullName) },
                    showFullName = true,
                )
            }
            if (state.searchLoadingMore || state.searchReposHasMore) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (state.searchLoadingMore) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CircularProgressIndicator(Modifier.size(14.dp), color = p.text, strokeWidth = 2.dp)
                            Text("加载中…", color = p.muted, fontSize = 11.sp)
                        }
                    } else {
                        LedgerLink("加载更多仓库", onClick = vm::loadMoreSearch)
                    }
                }
            }
        }
        if (!state.searching && activeTab == "users") {
            if (!state.searching && state.searchError == null && state.searchUsers.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("没搜到匹配的用户或组织", color = p.muted, fontSize = 11.sp)
            }
            state.searchUsers.forEachIndexed { index, user ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { vm.openAuthor(user.login) }.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("%02d".format(index + 1), modifier = Modifier.width(26.dp), color = p.muted, fontFamily = LedgerMono, fontSize = 10.sp)
                    MirrorAvatar(url = user.avatarUrl, name = user.login, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("@${user.login}", modifier = Modifier.weight(1f), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (user.isOrganization) { Spacer(Modifier.width(4.dp)); SquareTag("组织", p.blue) }
                    LedgerLink("看仓库 →", onClick = { vm.openAuthor(user.login) })
                }
                if (index < state.searchUsers.lastIndex) LedgerDivider()
            }
            if (state.searchLoadingMore || state.searchUsersHasMore) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (state.searchLoadingMore) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CircularProgressIndicator(Modifier.size(14.dp), color = p.text, strokeWidth = 2.dp)
                            Text("加载中…", color = p.muted, fontSize = 11.sp)
                        }
                    } else {
                        LedgerLink("加载更多用户/组织", onClick = vm::loadMoreSearch)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LedgerDivider(color = p.frame)
    }
}

@Composable
internal fun ProgressLedgerCard(state: UiState, vm: MainViewModel, showFilename: Boolean) {
    val p = LocalLedger.current
    val total = state.totalBytes
    val fraction = if (total != null && total > 0) {
        (state.progressBytes.toFloat() / total).coerceIn(0f, 1f)
    } else null
    val parsed = remember(state.input) { runCatching { GitHubUrl.parse(state.input) }.getOrNull() }
        ?.takeIf { it.kind != GitHubUrl.Kind.UNKNOWN }
    val eta = total?.let { t ->
        val remain = (t - state.progressBytes).coerceAtLeast(0L)
        if (state.speedBytes > 0 && remain > 0) fmtDuration(remain / state.speedBytes) else null
    }
    val nodeLabel = state.activeNodeId?.let {
        if (DownloadFailure.isDirectNode(it)) DownloadFailure.nodeDisplayName(it) else "节点 $it"
    } ?: "自动择优"
    val activeIsDirect = DownloadFailure.isDirectNode(state.activeNodeId)

    LedgerCard {
        if (showFilename) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state.downloadName ?: "正在下载",
                    modifier = Modifier.weight(1f),
                    color = p.text,
                    fontFamily = LedgerMono,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    fraction?.let { "${(it * 100).toInt()}%" } ?: "…",
                    color = p.green,
                    fontFamily = LedgerMono,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else {
            PathStep("01", false, "源", repoOfUrl(parsed).ifBlank { "GitHub 链接" }, parsed?.let { kindLabel(it.kind) } ?: "直链")
            PathStep("02", !activeIsDirect, if (activeIsDirect) "直连" else "镜像", nodeLabel, if (state.speedBytes > 0) fmtSpeed(state.speedBytes) else "连接中…")
            PathStep("03", false, "落地", state.downloadName ?: "文件", total?.let { fmtBytes(it) } ?: "")
        }
        LedgerProgress(fraction)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (total != null) "已下载 ${fmtBytes(state.progressBytes)} / ${fmtBytes(total)}" else "已下载 ${fmtBytes(state.progressBytes)}",
                modifier = Modifier.weight(1f),
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (state.speedBytes > 0) fmtSpeed(state.speedBytes) else "连接中…",
                color = p.text,
                fontFamily = LedgerMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Text(
            buildString {
                append(nodeLabel)
                if (eta != null) append(" · 剩余 $eta")
                if (fraction != null && !showFilename) append(" · ${(fraction * 100).toInt()}%")
            },
            color = p.muted,
            fontFamily = LedgerMono,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showFilename) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("源 →", color = p.muted, fontSize = 10.sp)
                Spacer(Modifier.width(6.dp))
                if (!activeIsDirect) {
                    MirrorMark(size = 8.dp)
                    Spacer(Modifier.width(4.dp))
                }
                Text(nodeLabel, color = if (activeIsDirect) p.text else p.green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                LedgerLink("暂停", onClick = vm::pauseDownload)
                Spacer(Modifier.width(8.dp))
                LedgerLink("取消", color = p.red, onClick = vm::cancelDownload)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                LedgerLink("暂停", onClick = vm::pauseDownload)
                Spacer(Modifier.width(10.dp))
                LedgerLink("取消下载", color = p.red, onClick = vm::cancelDownload)
            }
        }
    }
}

@Composable
internal fun PathStep(step: String, mirror: Boolean, kind: String, value: String, right: String) {
    val p = LocalLedger.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mirror) {
            MirrorBlock(step)
        } else {
            Box(
                Modifier.width(26.dp).height(19.dp).border(1.dp, p.frame),
                contentAlignment = Alignment.Center,
            ) {
                Text(step, color = p.text, fontFamily = LedgerMono, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(kind, color = p.muted, fontSize = 10.sp, modifier = Modifier.width(30.dp))
        Text(
            value,
            modifier = Modifier.weight(1f),
            color = if (mirror) p.green else p.text,
            fontFamily = LedgerMono,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (right.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(right, color = p.muted, fontFamily = LedgerMono, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
internal fun RecentRow(index: Int, row: HistoryRow, vm: MainViewModel) {
    val p = LocalLedger.current
    val failed = !row.ok
    val parsed = remember(row.url) { runCatching { GitHubUrl.parse(row.url) }.getOrNull() }
    val kind = parsed?.let { kindLabel(it.kind) }
    val repo = parsed?.let { repoOfUrl(it) }?.takeIf { it.isNotBlank() }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            "%02d".format(index + 1),
            modifier = Modifier.width(26.dp),
            color = if (failed) p.red else p.muted,
            fontFamily = LedgerMono,
            fontSize = 10.sp,
        )
        Column(
            modifier = Modifier.weight(1f).clickable {
                if (failed) vm.retryDownload(row) else vm.openFile(row.file)
            },
        ) {
            Text(
                row.title,
                color = if (failed) p.red else p.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (failed) (row.error ?: "下载失败")
                else listOfNotNull(kind, repo, DownloadFailure.nodeDisplayName(row.nodeId)).joinToString(" · "),
                color = if (failed) p.red else p.muted,
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (failed) {
                Text("失败", color = p.red, fontFamily = LedgerMono, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            } else {
                Text(fmtBytes(row.bytes), color = p.text, fontFamily = LedgerMono, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text(fmtTime(row.at), color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp)
            if (failed) {
                LedgerLink("重试", onClick = { vm.retryDownload(row) })
            } else {
                LedgerLink("分享", onClick = { vm.shareFile(row.file) })
            }
        }
    }
}

@Composable
internal fun SmallTextLink(text: String, color: Color, size: Int, onClick: () -> Unit) {
    Text(
        text,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 3.dp),
        color = color,
        fontSize = size.sp,
        fontWeight = FontWeight.Bold,
        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
        maxLines = 1,
    )
}

/**
 * 英文简介 / 仓库描述 / Release Notes 的展示块：默认原文，用户主动点「在线译成中文」才发送文本并切换译文，
 * 随时能切回原文；翻译失败时把原文复制和其他应用入口留在原地。
 */
@Composable
internal fun TranslatableText(
    text: String,
    state: UiState,
    vm: MainViewModel,
    modifier: Modifier = Modifier,
    color: Color,
    fontSize: Int,
    lineHeight: Int,
    maxLines: Int = Int.MAX_VALUE,
    fontWeight: FontWeight? = null,
    compact: Boolean = false,
) {
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    val key = text.trim()
    val translated = state.translations[key]
    var showOriginal by remember(key) { mutableStateOf(false) }
    val showTranslated = translated != null && !showOriginal
    Column(modifier) {
        Text(
            if (showTranslated) translated.orEmpty() else text,
            color = color,
            fontSize = fontSize.sp,
            lineHeight = lineHeight.sp,
            fontWeight = fontWeight,
            maxLines = if (showTranslated && maxLines != Int.MAX_VALUE) maxLines + 1 else maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (looksEnglish(key)) {
            Spacer(Modifier.height(2.dp))
            val small = if (compact) 10 else 11
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    key in state.translating -> Text("翻译中…", color = p.muted, fontSize = small.sp)
                    state.translateErrors[key] != null -> {
                        Column(Modifier.weight(1f)) {
                            Text(
                                state.translateErrors[key].orEmpty(),
                                color = p.red,
                                fontSize = small.sp,
                                lineHeight = (small + 3).sp,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SmallTextLink("重试", p.blue, small) { vm.translate(key) }
                                SmallTextLink("用其他应用翻译", p.blue, small) { vm.shareText(key) }
                                SmallTextLink("复制原文", p.muted, small) {
                                    clipboard.setText(AnnotatedString(key))
                                    vm.message("原文已复制")
                                }
                            }
                        }
                    }
                    translated != null -> {
                        SmallTextLink(if (showOriginal) "看译文" else "看原文", p.blue, small) {
                            showOriginal = !showOriginal
                        }
                        if (!compact) Text("在线翻译", color = p.muted, fontSize = small.sp)
                    }
                    else -> SmallTextLink("在线译成中文", p.blue, small) { vm.translate(key) }
                }
            }
        }
    }
}

package io.github.mihsian77.mirrorhub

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

@Composable
fun MirrorHubApp(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.msgSeq) {
        val msg = state.error ?: state.lastMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
    }

    val dark = isSystemInDarkTheme()
    MirrorHubTheme(dark) {
        val p = LocalLedger.current
        val repo = state.repoView
        val author = state.authorView
        when {
            state.settingsOpen -> SettingsScreen(state, vm, snackbar)
            state.authorOnTop && author != null -> AuthorScreen(author, state, vm, snackbar)
            repo != null -> RepoScreen(repo, state, vm, snackbar)
            author != null -> AuthorScreen(author, state, vm, snackbar)
            else -> Scaffold(
                topBar = { LedgerMasthead() },
                bottomBar = { LedgerIndexNav(state.tab, vm::selectTab) },
                snackbarHost = { LedgerSnackbarHost(snackbar) },
                containerColor = p.bg,
            ) { padding ->
                val content = Modifier.fillMaxSize().padding(padding).imePadding()
                when (state.tab) {
                    TAB_HOME -> HomeScreen(state, vm, content)
                    TAB_DOWNLOADS -> DownloadsScreen(state, vm, content)
                    TAB_FAVORITES -> FavoritesScreen(state, vm, content)
                    else -> NodesScreen(state, vm, content)
                }
            }
        }
    }
}

// ---------- 首页 ----------

@Composable
private fun HomeScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val parsed = remember(state.input) { runCatching { GitHubUrl.parse(state.input) }.getOrNull() }
        ?.takeIf { it.kind != GitHubUrl.Kind.UNKNOWN }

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
            LedgerScreenHeading("加速链路", 1, "GITHUB → 镜像节点 → 本地文件", footer = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "本机可验证传输层 · 无账号 · 不收集",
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
                title = "粘贴链接 / 搜作者或项目",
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

        item {
            LedgerSectionLabel(
                index = if (state.downloading) "03" else "02",
                title = "最近",
                action = if (state.history.isNotEmpty()) "全部 →" else null,
                onAction = if (state.history.isNotEmpty()) ({ vm.selectTab(TAB_DOWNLOADS) }) else null,
            )
        }
        if (state.history.isEmpty()) {
            item {
                LedgerEmpty(
                    "还没有下载记录",
                    "把 Release、raw 或 blob 链接贴到上面，节点坏了会自动换下一个",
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
private fun UpdateBannerCard(update: GitHubApi.AppUpdate, state: UiState, vm: MainViewModel) {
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
            else "缺少发布摘要时不自动下载安装；请到 GitHub 版本页手动下载并核对。",
            color = p.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun HomeHealthBar(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val ok = state.nodes.filter { it.ok == true }
    val latencies = ok.mapNotNull { it.latencyMs }
    val avgLatency = if (latencies.isNotEmpty()) latencies.average().toLong() else null
    val speeds = ok.mapNotNull { it.speedBytesPerSec }.filter { it > 0 }
    val avgSpeed = if (speeds.isNotEmpty()) speeds.average().toLong() else null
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
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HealthStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val p = LocalLedger.current
    Column(modifier) {
        Text(label, color = p.muted, fontSize = 9.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = color, fontFamily = LedgerMono, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LinkCardContent(state: UiState, vm: MainViewModel, parsed: GitHubUrl?) {
    val p = LocalLedger.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LedgerCard {
        LedgerTextField(
            value = state.input,
            onValueChange = vm::onInputChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = "粘贴 GitHub 链接，或输入作者 / 项目名搜索",
            mono = true,
            singleLine = false,
            maxLines = 3,
        )
        if (parsed != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("识别", color = p.muted, fontSize = 10.sp)
                Spacer(Modifier.width(6.dp))
                Text(
                    kindLabel(parsed.kind),
                    color = p.blue,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                )
                val tail = listOfNotNull(
                    repoOfUrl(parsed).takeIf { it.isNotBlank() },
                    parsed.ref?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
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
        } else if (state.input.isNotBlank()) {
            Text(
                "不是完整链接：点右边按钮按作者 / 项目名搜索，或粘贴 Release、raw、仓库地址",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LedgerButton(
                text = when {
                    parsed != null -> if (state.downloading) "加入下载队列 →" else "开始下载 →"
                    state.searching -> "搜索中…"
                    else -> "搜索作者 / 项目"
                },
                onClick = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    if (parsed != null) vm.download() else vm.search()
                },
                enabled = state.input.isNotBlank() && !state.searching,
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
private fun SearchSection(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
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
            LedgerChip("仓库 ${state.searchRepos.size}", state.searchTab == "repos") { vm.setSearchTab("repos") }
            LedgerChip("作者 ${state.searchUsers.size}", state.searchTab == "users") { vm.setSearchTab("users") }
        }
        if (state.searching) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), color = p.text, strokeWidth = 2.dp)
                Text("正在搜索仓库和作者…", color = p.muted, fontSize = 11.sp)
            }
        }
        state.searchError?.let { err ->
            Spacer(Modifier.height(8.dp))
            Text(err, color = p.red, fontSize = 11.sp, lineHeight = 16.sp)
        }
        if (!state.searching && state.searchTab == "repos") {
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
                Text("没搜到匹配的仓库，换个项目名或查看作者页", color = p.muted, fontSize = 11.sp)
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
        if (!state.searching && state.searchTab == "users") {
            if (!state.searching && state.searchError == null && state.searchUsers.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("没搜到匹配的作者", color = p.muted, fontSize = 11.sp)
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
                        LedgerLink("加载更多作者", onClick = vm::loadMoreSearch)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LedgerDivider(color = p.frame)
    }
}

@Composable
private fun ProgressLedgerCard(state: UiState, vm: MainViewModel, showFilename: Boolean) {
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
        if (DownloadFailure.isDirectNode(it)) "直连 GitHub" else "节点 $it"
    } ?: "自动择优"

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
            PathStep("02", true, if (DownloadFailure.isDirectNode(state.activeNodeId)) "直连" else "镜像", nodeLabel, if (state.speedBytes > 0) fmtSpeed(state.speedBytes) else "连接中…")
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
                MirrorMark(size = 8.dp)
                Spacer(Modifier.width(4.dp))
                Text(nodeLabel, color = p.green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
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
private fun PathStep(step: String, mirror: Boolean, kind: String, value: String, right: String) {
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
private fun RecentRow(index: Int, row: HistoryRow, vm: MainViewModel) {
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
private fun SmallTextLink(text: String, color: Color, size: Int, onClick: () -> Unit) {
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
private fun TranslatableText(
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

// ---------- 文件管理 ----------

@Composable
private fun DownloadsScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    val files = state.files
    val failed = state.history.filter { !it.ok }
    val grouped = files.groupBy { it.category }
    val fileQuery = state.fileQuery.trim()
    val filtered = files
        .filter { state.fileFilter == null || it.category == state.fileFilter }
        .filter { fileQuery.isEmpty() || it.name.contains(fileQuery, ignoreCase = true) }
        .let { list ->
            when (state.fileSort) {
                "name" -> list.sortedBy { it.name.lowercase() }
                "size" -> list.sortedByDescending { it.bytes }
                else -> list.sortedByDescending { it.at }
            }
        }
    val waiting = state.downloadQueue.filter { it.status != "running" }
    var pendingDelete by remember { mutableStateOf<FileRow?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf(setOf<String>()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    var exportRow by remember { mutableStateOf<FileRow?>(null) }
    var receiptRow by remember { mutableStateOf<HistoryRow?>(null) }
    val clipboard = LocalClipboardManager.current

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item { LedgerScreenHeading("文件", 2, "LOCAL ARTIFACTS / 本地产物清单") }
        item { Spacer(Modifier.height(8.dp)) }
        item { ExportDirSection(state, vm) }
        item { Spacer(Modifier.height(4.dp)) }
        item { WifiOnlySection(state, vm) }
        item { Spacer(Modifier.height(4.dp)) }

        if (state.exportFailures.isNotEmpty()) {
            item {
                LedgerSectionLabel(
                    title = "自动复制失败 · ${state.exportFailures.size}",
                    action = "清空",
                    actionColor = p.red,
                    onAction = vm::clearExportFailures,
                )
            }
            itemsIndexed(state.exportFailures) { index, row ->
                ExportFailureRow(row, vm, showDivider = index < state.exportFailures.lastIndex)
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        if (state.downloading) {
            item { LedgerSectionLabel(title = "进行中 · 1", caption = "任务条显示当前节点、速度与剩余时间") }
            item { ProgressLedgerCard(state, vm, showFilename = true) }
            item { Spacer(Modifier.height(8.dp)) }
        }

        if (waiting.isNotEmpty()) {
            item {
                LedgerSectionLabel(
                    title = if (state.wifiWaiting) "等待 Wi‑Fi · ${waiting.size}" else "等待 / 暂停 · ${waiting.size}",
                    caption = if (state.wifiWaiting) "当前不是 Wi‑Fi，任务不会消耗移动流量" else null,
                    action = "清空等待",
                    onAction = vm::clearIdleQueue,
                )
            }
            itemsIndexed(waiting) { index, task ->
                QueueRow(task, vm, wifiWaiting = state.wifiWaiting, showDivider = index < waiting.lastIndex)
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        if (failed.isNotEmpty()) {
            item {
                LedgerSectionLabel(
                    title = "失败 · ${failed.size}",
                    caption = "任务失败会保留已下片段，重试可续传",
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LedgerLink("全部重试", onClick = vm::retryAllFailed)
                    LedgerLink("清空失败记录", color = p.red, onClick = vm::clearFailedHistory)
                }
            }
            itemsIndexed(failed) { index, row ->
                FailedRow(row, vm, showDivider = index < failed.lastIndex)
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        item {
            LedgerSectionLabel(
                title = "已完成 · ${files.size}",
                caption = if (files.isNotEmpty()) {
                    if (selectionMode) "点文件选择，可批量删除" else "看本地路径与打开方式"
                } else null,
                action = if (files.isNotEmpty()) (if (selectionMode) "取消多选" else "多选") else null,
                onAction = if (files.isNotEmpty()) ({
                    selectionMode = !selectionMode
                    if (!selectionMode) selectedPaths = emptySet()
                }) else null,
            )
        }
        if (selectionMode && filtered.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("已选 ${selectedPaths.size}", color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    LedgerLink("全选当前", onClick = { selectedPaths = filtered.map { it.path }.toSet() })
                    if (selectedPaths.isNotEmpty()) {
                        LedgerLink("清空", color = p.muted, onClick = { selectedPaths = emptySet() })
                        LedgerLink("删除已选", color = p.red, onClick = { confirmBatchDelete = true })
                    }
                }
            }
        }
        if (files.isNotEmpty()) {
            item {
                LedgerTextField(
                    value = state.fileQuery,
                    onValueChange = vm::setFileQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "搜文件名",
                    fontSize = 12,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                ) {
                    item {
                        LedgerChip("全部 ${files.size}", state.fileFilter == null) { vm.setFileFilter(null) }
                    }
                    items(FileCategory.ORDER.filter { (grouped[it]?.size ?: 0) > 0 }) { cat ->
                        LedgerChip(
                            "$cat ${grouped[cat]?.size ?: 0}",
                            state.fileFilter == cat,
                        ) { vm.setFileFilter(cat) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SortCell("最新", state.fileSort == "time") { vm.setFileSort("time") }
                    Spacer(Modifier.width(6.dp))
                    SortCell("名称", state.fileSort == "name") { vm.setFileSort("name") }
                    Spacer(Modifier.width(6.dp))
                    SortCell("大小", state.fileSort == "size") { vm.setFileSort("size") }
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        when {
            files.isEmpty() && !state.downloading -> item {
                LedgerEmpty(
                    "还没有下载文件",
                    "下载完的文件会出现在这里，按类型分组，点一下用别的应用打开",
                    "去粘贴链接",
                ) { vm.selectTab(TAB_HOME) }
            }
            filtered.isEmpty() -> item {
                LedgerEmpty("没有匹配的文件", "换个关键词，或者清掉上面的分类筛选")
            }
            else -> itemsIndexed(filtered) { index, row ->
                val receipt = state.history.firstOrNull {
                    it.ok && it.file == row.path && !it.sha256.isNullOrBlank()
                }
                val selected = row.path in selectedPaths
                FileRowItem(
                    row = row,
                    receipt = receipt,
                    vm = vm,
                    showDivider = index < filtered.lastIndex,
                    onMore = { exportRow = row },
                    onReceipt = { receiptRow = receipt },
                    selected = if (selectionMode) selected else null,
                    onToggle = if (selectionMode) ({
                        selectedPaths = if (selected) selectedPaths - row.path else selectedPaths + row.path
                    }) else null,
                )
            }
        }

        item {
            Spacer(Modifier.height(10.dp))
            Text(
                "这里列出应用内下载目录的文件；导出的副本在所选保存目录里，删这里不会删副本。",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    }

    exportRow?.let { row ->
        val receipt = state.history.firstOrNull { it.ok && it.file == row.path && !it.sha256.isNullOrBlank() }
        val canObtainium = vm.canOpenInObtainium(row.path)
        val canAppManager = vm.canOpenInAppManager(row.path)
        val isApk = row.name.lowercase().endsWith(".apk")
        AlertDialog(
            onDismissRequest = { exportRow = null },
            shape = RectangleShape,
            containerColor = p.panel,
            title = {
                Text("文件操作 · ${row.name}", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            text = {
                Column {
                    Text(
                        "${fmtBytes(row.bytes)} · ${row.path}",
                        color = p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LedgerLink("用其他应用打开", onClick = { exportRow = null; vm.openFile(row.path) })
                        LedgerLink("分享", onClick = { exportRow = null; vm.shareFile(row.path) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LedgerLink("复制路径", onClick = {
                            clipboard.setText(AnnotatedString(row.path))
                            vm.message("路径已复制")
                        })
                        if (receipt != null) LedgerLink("下载凭证", onClick = { exportRow = null; receiptRow = receipt })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LedgerLink("另存为…", onClick = { exportRow = null; vm.requestSaveAs(row.path) })
                        if (state.exportDirName != null) {
                            LedgerLink("存到已选目录", onClick = { exportRow = null; vm.exportFileToDir(row.path) })
                        }
                    }
                    if (canObtainium) {
                        LedgerLink("交给 Obtainium 添加", onClick = { exportRow = null; vm.openInObtainium(row.path) })
                    }
                    if (canAppManager) {
                        LedgerLink("用 AppManager 检查", onClick = { exportRow = null; vm.openInAppManager(row.path) })
                    }
                    if (isApk) {
                        LedgerLink("用系统安装器打开", onClick = { exportRow = null; vm.installWithSystem(row.path) })
                    }
                    if (canObtainium || canAppManager || isApk) {
                        Text(
                            "外部工具只负责打开链接或文件，安装确认仍由系统弹窗完成；没装对应工具时入口不显示。",
                            color = p.muted,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LedgerLink("删除文件", color = p.red, onClick = {
                        exportRow = null
                        pendingDelete = row
                    })
                }
            },
            confirmButton = {
                LedgerLink("关闭", color = p.muted, onClick = { exportRow = null })
            },
        )
    }

    receiptRow?.let { row ->
        AlertDialog(
            onDismissRequest = { receiptRow = null },
            shape = RectangleShape,
            containerColor = p.panel,
            title = {
                Text("下载凭证", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    row.receiptText(),
                    color = p.text,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                )
            },
            confirmButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LedgerLink("复制文本", onClick = {
                        clipboard.setText(AnnotatedString(row.receiptText()))
                        vm.message("下载凭证已复制")
                    })
                    Spacer(Modifier.width(12.dp))
                    LedgerLink("复制 JSON", onClick = {
                        clipboard.setText(AnnotatedString(row.receiptJson()))
                        vm.message("JSON 凭证已复制")
                    })
                }
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LedgerLink("分享", onClick = { vm.shareText(row.receiptText()) })
                    Spacer(Modifier.width(8.dp))
                    LedgerLink("关闭", color = p.muted, onClick = { receiptRow = null })
                }
            },
        )
    }

    pendingDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = RectangleShape,
            containerColor = p.panel,
            title = {
                Text("删除这个文件？", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "${row.name}\n${fmtBytes(row.bytes)}，删了要重新下。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            },
            confirmButton = {
                LedgerLink("删除", color = p.red, onClick = {
                    vm.deleteFile(row.path)
                    pendingDelete = null
                })
            },
            dismissButton = {
                LedgerLink("取消", color = p.muted, onClick = { pendingDelete = null })
            },
        )
    }

    if (confirmBatchDelete) {
        AlertDialog(
            onDismissRequest = { confirmBatchDelete = false },
            shape = RectangleShape,
            containerColor = p.panel,
            title = {
                Text("删除选中的 ${selectedPaths.size} 个文件？", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "只删除应用内下载目录里的这些文件，已导出到自定义目录的副本不受影响；删了要重新下。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            },
            confirmButton = {
                LedgerLink("删除", color = p.red, onClick = {
                    val paths = selectedPaths.toList()
                    confirmBatchDelete = false
                    selectedPaths = emptySet()
                    selectionMode = false
                    vm.deleteFiles(paths)
                })
            },
            dismissButton = {
                LedgerLink("取消", color = p.muted, onClick = { confirmBatchDelete = false })
            },
        )
    }
}

@Composable
private fun QueueRow(task: DownloadTask, vm: MainViewModel, wifiWaiting: Boolean, showDivider: Boolean) {
    val p = LocalLedger.current
    val total = task.totalBytes
    val fraction = if (total != null && total > 0) (task.progressBytes.toFloat() / total).coerceIn(0f, 1f) else null
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    task.title.ifBlank { task.url },
                    modifier = Modifier.weight(1f),
                    color = p.text,
                    fontFamily = LedgerMono,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val waitingWifi = task.pausedByWifi || (task.status == "queued" && wifiWaiting)
                Text(
                    when {
                        waitingWifi -> "等待 Wi‑Fi"
                        task.status == "paused" -> "已暂停"
                        else -> "等待中"
                    },
                    color = if (waitingWifi || task.status == "paused") p.blue else p.muted,
                    fontSize = 10.sp,
                )
            }
            if (total != null || task.progressBytes > 0) {
                Spacer(Modifier.height(3.dp))
                LedgerProgress(fraction)
                Spacer(Modifier.height(2.dp))
                Text(
                    if (total != null) "${fmtBytes(task.progressBytes)} / ${fmtBytes(total)}" else fmtBytes(task.progressBytes),
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                )
            }
            task.error?.let {
                Spacer(Modifier.height(2.dp))
                Text(it, color = p.muted, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (task.status == "paused" && !task.pausedByWifi) {
                    LedgerLink("继续", onClick = { vm.resumeTask(task.id) })
                }
                LedgerLink("移出队列", color = p.red, onClick = { vm.cancelTask(task.id) })
            }
        }
        if (showDivider) LedgerDivider()
    }
}

@Composable
private fun FailedRow(row: HistoryRow, vm: MainViewModel, showDivider: Boolean) {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    row.title,
                    color = p.red,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    row.error ?: "下载失败",
                    color = p.red.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append(fmtTime(row.at))
                        if (row.bytes > 0) append(" · 已下 ${fmtBytes(row.bytes)}")
                    },
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            LedgerLink("重试", onClick = { vm.retryDownload(row) })
        }
        if (showDivider) LedgerDivider()
    }
}

@Composable
private fun ExportFailureRow(row: ExportFailure, vm: MainViewModel, showDivider: Boolean) {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    row.name,
                    color = p.red,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    row.message,
                    color = p.red.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(fmtTime(row.at), color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                LedgerLink("重试", onClick = { vm.exportFileToDir(row.path) })
                LedgerLink("移除", color = p.muted, onClick = { vm.dismissExportFailure(row.path) })
            }
        }
        if (showDivider) LedgerDivider()
    }
}

@Composable
private fun ExportDirSection(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("保存目录", modifier = Modifier.weight(1f), color = p.muted, fontSize = 10.sp)
            LedgerLink("更改", onClick = vm::requestExportDir)
        }
        Text(
            state.exportDirName ?: "应用私有目录",
            color = p.text,
            fontFamily = if (state.exportDirName != null) LedgerMono else LedgerSans,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.exportDirName?.let { "下载完成后复制到「$it」" }
                    ?: "只存在应用私有目录，卸载应用会一起删掉。选个目录可以复制一份到那里",
                modifier = Modifier.weight(1f),
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
            if (state.exportDirName != null) {
                LedgerLink("取消", color = p.muted, onClick = { vm.setExportTree(null) })
            }
        }
        if (state.exportDirName != null) {
            Spacer(Modifier.height(4.dp))
            LedgerToggle(state.exportAuto, "自动复制", vm::setExportAuto)
        }
        Spacer(Modifier.height(8.dp))
        LedgerDivider()
    }
}

@Composable
private fun WifiOnlySection(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LedgerToggle(state.wifiOnly, "仅 Wi-Fi 下载", vm::setWifiOnly)
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    state.wifiWaiting -> "当前网络不是 Wi-Fi，下载已暂停等待；连上 Wi-Fi 自动继续"
                    state.wifiOnly -> "只在 Wi-Fi / 以太网下下载；切到移动网络会暂停，连回后自动继续"
                    else -> "移动网络下也会开始排队任务"
                },
                modifier = Modifier.weight(1f),
                color = if (state.wifiWaiting) p.blue else p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("并发连接", color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            listOf(2, 4, 8).forEach { n ->
                LedgerChip(
                    label = "$n",
                    selected = state.connections == n,
                    onClick = { vm.setConnections(n) },
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            "单节点多连接 Range 分块数，默认 4；只影响之后新开始或继续的下载，节点不支持 Range 时自动回退单流。",
            color = p.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
        Spacer(Modifier.height(8.dp))
        LedgerDivider()
    }
}

@Composable
private fun SettingsScreen(state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    var confirmCleanParts by remember { mutableStateOf(false) }
    val stats = state.dataStats

    Scaffold(
        topBar = {
            LedgerSubTopBar(
                backLabel = "首页",
                onBack = vm::closeSettings,
                actionLabel = "刷新",
                onAction = {
                    vm.refreshDataStats()
                    vm.message("本机数据与诊断摘要已刷新")
                },
            )
        },
        snackbarHost = { LedgerSnackbarHost(snackbar) },
        containerColor = p.bg,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item {
                LedgerScreenHeading(
                    title = "设置 / 关于",
                    number = 0,
                    subtitle = "APPENDIX / 本机数据与诊断",
                    numberLabel = "附页",
                )
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LedgerChip(
                        label = "关于与隐私",
                        selected = state.settingsTab == "about",
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setSettingsTab("about") },
                    )
                    LedgerChip(
                        label = "数据与诊断",
                        selected = state.settingsTab == "data",
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setSettingsTab("data") },
                    )
                    LedgerChip(
                        label = "反馈与提交",
                        selected = state.settingsTab == "feedback",
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setSettingsTab("feedback") },
                    )
                }
            }
            item { Spacer(Modifier.height(10.dp)) }

            if (state.settingsTab == "about") {
                item { LedgerSectionLabel("01", "关于 MirrorHub") }
                item {
                    LedgerCard {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "MirrorHub",
                                modifier = Modifier.weight(1f),
                                color = p.text,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                            )
                            Text(
                                "v${state.appVersion.ifBlank { "未知" }} · build ${state.appVersionCode}",
                                color = p.muted,
                                fontFamily = LedgerMono,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            "GitHub 工件的可验证传输层：节点体检与测速、下载选路、SHA-256 校验和下载凭证。",
                            color = p.text,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                        )
                        Text(
                            "Android API ${state.androidApi} · ABI ${state.deviceAbis.joinToString("/").ifBlank { "未读取" }} · 应用 MIT License",
                            color = p.muted,
                            fontFamily = LedgerMono,
                            fontSize = 9.sp,
                            lineHeight = 14.sp,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LedgerLink(
                                "项目主页 ↗",
                                onClick = { vm.openInBrowser("https://github.com/mihsian77/MirrorHub") },
                            )
                            Text("许可与第三方声明见下方", color = p.muted, fontSize = 10.sp)
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
                item { LedgerSectionLabel("02", "隐私口径") }
                item {
                    LedgerCard {
                        SettingsNote("不建账号、不做统计、不自动上传使用数据；设置与记录只存应用私有目录，系统备份已关闭。只有你主动提交反馈时，才会把表单内容和版本 / API / ABI 发给匿名中继或 GitHub。")
                        SettingsNote("GitHub Token 仅用于 GitHub API；用 Android Keystore 加密保存，不明文落盘，也不会发给加速节点。")
                        SettingsNote("测速与下载会连接镜像节点和 GitHub；只有你点「翻译」的那段文本（最多 2000 字符）会发给在线翻译服务（MyMemory / Google 翻译）。")
                        SettingsNote("系统分享进来的文本只在本地解析，不整段上传；诊断摘要也只在本机生成，不会自动发送。")
                        SettingsNote("仓库 README、应用更新检查和 Token 校验只通过 GitHub API 获取；只在你点「翻译」时发送对应公开文字。")
                        SettingsNote("私有仓库当前不展示、不收藏、不下载；仅 Wi-Fi 模式切到移动网络会暂停当前任务，连回 Wi-Fi 自动继续。")
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
                item { LedgerSectionLabel("03", "第三方组件与许可") }
                item {
                    LedgerCard {
                        SettingsNote("Kotlin、kotlinx.coroutines、kotlinx.serialization — Apache-2.0")
                        SettingsNote("AndroidX Core、Activity Compose、Lifecycle、Compose UI / Material3 — Apache-2.0")
                        SettingsNote("MirrorHub 自身代码与内置节点数据 — MIT License。各组件的版权与许可见其发布仓库。")
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
                item { LedgerSectionLabel("04", "应用更新") }
                item { AppUpdateSection(state, vm) }
            } else if (state.settingsTab == "feedback") {
                item { FeedbackTabContent(state, vm) }
            } else {
                item { LedgerSectionLabel("01", "本机数据与缓存") }
                item {
                    LedgerCard {
                        DataStatRow(
                            title = "下载目录",
                            detail = "完成文件 ${stats.downloadFiles} 个 · ${Diagnostics.formatBytes(stats.downloadBytes)}\n" +
                                "孤立片段 ${stats.orphanParts} 个 · ${Diagnostics.formatBytes(stats.orphanBytes)}",
                            actionLabel = if (stats.orphanParts > 0) "清理孤立片段" else null,
                            actionColor = p.red,
                            onAction = { confirmCleanParts = true },
                        )
                        LedgerDivider()
                        DataStatRow(
                            title = "翻译缓存",
                            detail = "${stats.translationCount} 条 · ${Diagnostics.formatBytes(stats.translationBytes)}",
                            actionLabel = if (stats.translationCount > 0) "清理" else null,
                            onAction = vm::clearTranslationCache,
                        )
                        LedgerDivider()
                        DataStatRow(
                            title = "测速缓存",
                            detail = "${stats.probeCount} 条 · ${Diagnostics.formatBytes(stats.probeBytes)}",
                            actionLabel = if (stats.probeCount > 0 && !state.probing) "清理" else null,
                            onAction = vm::clearProbeCache,
                        )
                        LedgerDivider()
                        DataStatRow(
                            title = "最近搜索",
                            detail = "${stats.searchCount} 条 · ${Diagnostics.formatBytes(stats.searchBytes)}",
                            actionLabel = if (stats.searchCount > 0) "清理" else null,
                            onAction = vm::clearRecentSearches,
                        )
                        LedgerDivider()
                        DataStatRow(
                            title = "失败记录",
                            detail = "${stats.failedCount} 条 · ${Diagnostics.formatBytes(stats.failedBytes)}",
                            actionLabel = if (stats.failedCount > 0) "清理" else null,
                            actionColor = p.red,
                            onAction = vm::clearFailedHistory,
                        )
                    }
                }
                item { Spacer(Modifier.height(6.dp)) }
                item {
                    Text(
                        "缓存只存在应用私有目录，清理后不影响已下载文件。孤立片段只包括队列未引用的 .part / .meta / .meta.tmp；队列中的进度和已完成文件不动。",
                        color = p.muted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                }
                item { Spacer(Modifier.height(12.dp)) }
                item {
                    LedgerSectionLabel(
                        index = "02",
                        title = "脱敏诊断摘要",
                        action = if (state.diagnosticsText.isNotBlank()) "复制" else null,
                        onAction = if (state.diagnosticsText.isNotBlank()) ({
                            clipboard.setText(AnnotatedString(state.diagnosticsText))
                            vm.message("诊断摘要已复制")
                        }) else null,
                    )
                }
                item {
                    LedgerCard {
                        Text(
                            state.diagnosticsText.ifBlank { "点右上角「刷新」生成诊断摘要。" },
                            color = if (state.diagnosticsText.isBlank()) p.muted else p.text,
                            fontFamily = LedgerMono,
                            fontSize = 9.sp,
                            lineHeight = 14.sp,
                            maxLines = 14,
                            overflow = TextOverflow.Ellipsis,
                        )
                        LedgerDivider()
                        Text(
                            "只在本机生成，不写日志、不上传；链接、token、授权头和本地绝对路径已去掉，队列与失败记录只留状态和中文原因。",
                            color = p.muted,
                            fontSize = 10.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (confirmCleanParts) {
        AlertDialog(
            onDismissRequest = { confirmCleanParts = false },
            shape = RectangleShape,
            containerColor = p.panel,
            title = {
                Text("清理孤立片段？", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "将删除 ${stats.orphanParts} 个未被下载队列引用的 .part / .meta 临时片段，释放约 ${Diagnostics.formatBytes(stats.orphanBytes)}。\n已完成文件和队列中任务的进度不受影响。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            },
            confirmButton = {
                LedgerLink("清理", color = p.red, onClick = {
                    confirmCleanParts = false
                    vm.cleanOrphanParts()
                })
            },
            dismissButton = {
                LedgerLink("取消", color = p.muted, onClick = { confirmCleanParts = false })
            },
        )
    }
}

@Composable
private fun SettingsNote(text: String) {
    val p = LocalLedger.current
    Text("· $text", color = p.text, fontSize = 11.sp, lineHeight = 17.sp)
}

@Composable
private fun DataStatRow(
    title: String,
    detail: String,
    actionLabel: String?,
    actionColor: Color? = null,
    onAction: (() -> Unit)? = null,
) {
    val p = LocalLedger.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(detail, color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp, lineHeight = 14.sp)
        }
        if (actionLabel != null && onAction != null) {
            LedgerLink(actionLabel, color = actionColor ?: p.blue, onClick = onAction)
        }
    }
}

@Composable
private fun FileRowItem(
    row: FileRow,
    receipt: HistoryRow?,
    vm: MainViewModel,
    showDivider: Boolean,
    onMore: () -> Unit,
    onReceipt: () -> Unit,
    selected: Boolean? = null,
    onToggle: (() -> Unit)? = null,
) {
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    var shaOpen by remember(row.path) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected != null) {
                    SquareTag(if (selected) "已选" else "未选", if (selected) p.blue else p.muted)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    row.name,
                    modifier = Modifier.weight(1f).clickable {
                        if (onToggle != null) onToggle() else vm.openFile(row.path)
                    },
                    color = p.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${fmtBytes(row.bytes)} · ${fmtTime(row.at)}",
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(row.category, color = p.muted, fontSize = 10.sp)
            receipt?.sha256?.let { digest ->
                Spacer(Modifier.height(2.dp))
                Text(
                    if (shaOpen) "SHA-256 $digest · ${receipt.digestStatus()}"
                    else "SHA-256 ${digest.take(12)}… · ${receipt.digestStatus()} · 点开",
                    modifier = Modifier.clickable { shaOpen = !shaOpen },
                    color = if (digest.equals(receipt.expectedSha256, ignoreCase = true)) p.green else p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                if (shaOpen) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LedgerLink("复制完整 SHA-256", onClick = {
                            clipboard.setText(AnnotatedString(digest))
                            vm.message("SHA-256 已复制")
                        })
                        LedgerLink("查看凭证", onClick = onReceipt)
                    }
                }
            }
            if (receipt != null && receipt.route.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "下载路线：${receipt.route.size} 个线路未成，改用 ${DownloadFailure.nodeDisplayName(receipt.nodeId)}",
                    modifier = Modifier.clickable(onClick = onReceipt),
                    color = p.muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (row.shownPath.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "./" + row.shownPath,
                    modifier = Modifier.clickable {
                        clipboard.setText(AnnotatedString(row.path))
                        vm.message("路径已复制")
                    },
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (onToggle != null && selected != null) {
                    LedgerLink(if (selected) "取消选择" else "选择", onClick = onToggle)
                } else {
                    LedgerLink("打开 ↗", onClick = { vm.openFile(row.path) })
                    LedgerLink("更多", color = p.muted, onClick = onMore)
                }
            }
        }
        if (showDivider) LedgerDivider()
    }
}

// ---------- 收藏 ----------

@Composable
private fun FavoritesScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item { LedgerScreenHeading("收藏", 3, "WATCHLIST / 收藏与关注") }
        item { Spacer(Modifier.height(6.dp)) }
        item { LedgerSectionLabel("01", "添加关注") }
        item {
            LedgerCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LedgerTextField(
                        value = state.favInput,
                        onValueChange = vm::onFavInputChange,
                        modifier = Modifier.weight(1f),
                        placeholder = "作者或 owner/repo",
                    )
                    LedgerButton("收藏", vm::addFavorite, height = 52.dp)
                }
                state.favMessage?.let {
                    Text(it, color = p.blue, fontSize = 11.sp)
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
        item {
            LedgerSectionLabel(
                index = "02",
                title = "已收藏",
                action = if (state.favorites.isNotEmpty()) (if (state.favChecking) "检查中…" else "刷新") else null,
                onAction = if (state.favorites.isNotEmpty()) vm::refreshFavorites else null,
            )
        }
        if (state.favorites.isEmpty()) {
            item { LedgerEmpty("还没有收藏", "填个作者名试试，比如 mihsian77") }
        } else {
            itemsIndexed(state.favorites) { index, fav ->
                FavoriteRow(index, fav, vm)
                if (index < state.favorites.lastIndex) LedgerDivider()
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { LedgerSectionLabel(index = "03", title = "GitHub token（可选）") }
        item { TokenSection(state, vm) }
    }
}

@Composable
private fun TokenSection(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    LedgerCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("状态", modifier = Modifier.weight(1f), color = p.muted, fontSize = 10.sp)
            SquareTag(
                if (state.tokenSaved) "已保存" else "未设置",
                if (state.tokenSaved) p.green else p.muted,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "作用：只提高公开仓库的 GitHub API 查询额度（不填约 60 次/小时，填了约 5000 次/小时），用于作者仓库列表、仓库信息/Release/tag、收藏更新检查。不提高文件下载速度，也不支持查看或下载私有仓库。",
            color = p.text,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "安全：设置后接口请求只直连 api.github.com，不经过第三方镜像节点；私有仓库即使 token 有权限也不会显示、收藏或交给节点；token 用系统密钥库加密后只存本机，不参与系统备份。",
            color = p.muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(6.dp))
        LedgerDivider(color = p.line2)
        Spacer(Modifier.height(6.dp))
        Text("怎么获取（公开信息只读，不需要写权限）", color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LedgerLink(
                "打开 Classic 申请页 ↗",
                modifier = Modifier.weight(1f),
                onClick = { vm.openInBrowser("https://github.com/settings/tokens/new?description=MirrorHub&scopes=") },
            )
            Spacer(Modifier.width(8.dp))
            LedgerLink(
                "Fine-grained 申请页 ↗",
                onClick = { vm.openInBrowser("https://github.com/settings/personal-access-tokens/new") },
            )
        }
        Text(
            "Classic（最简单）：登录 GitHub → Note 填 MirrorHub → Expiration 按需选 → Scopes 不用勾任何权限 → 点 Generate token → 复制 ghp_ 开头的字符串粘贴到下面。\n" +
                "Fine-grained：Repository access 选 Public Repositories（只读）→ 生成后复制 github_pat_ 开头的字符串。\n" +
                "token 只显示一次；过期或撤销后会失效。接口或仓库页一直失败时，回这里清除 token 改走镜像节点。",
            color = p.muted,
            fontSize = 11.sp,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(8.dp))
        LedgerTextField(
            value = state.tokenInput,
            onValueChange = vm::onTokenInputChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = if (state.tokenSaved) "输入新 token 可替换已保存的" else "ghp_… 或 github_pat_…",
            password = true,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.tokenSaved) "已加密保存在本机" else "不填也能用，优先走镜像节点",
                modifier = Modifier.weight(1f),
                color = p.muted,
                fontSize = 10.sp,
            )
            if (state.tokenSaved) {
                LedgerLink("清除", color = p.red, onClick = vm::clearToken)
                Spacer(Modifier.width(8.dp))
            }
            LedgerLink(
                "保存",
                enabled = state.tokenInput.isNotBlank(),
                onClick = vm::saveToken,
            )
        }
        if (state.tokenSaved) {
            Text(
                "直连 api.github.com 不通时（接口或仓库页一直失败），可点「清除」改走镜像节点。",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LedgerLink(
                if (state.tokenChecking) "校验中…" else "校验 token",
                enabled = !state.tokenChecking && (state.tokenSaved || state.tokenInput.isNotBlank()),
                onClick = vm::checkToken,
            )
            Text(
                "直连 api.github.com 调 /user，不经过镜像节点",
                color = p.muted,
                fontSize = 10.sp,
            )
        }
        state.tokenCheck?.let { check ->
            Spacer(Modifier.height(2.dp))
            Text(
                if (check.ok) {
                    val quota = if (check.remaining != null && check.limit != null) " · API 额度 ${check.remaining}/${check.limit}（本小时）" else ""
                    "有效：${check.login ?: "GitHub 用户"}$quota"
                } else {
                    check.message ?: "校验失败"
                },
                color = if (check.ok) p.green else p.red,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun FeedbackTabContent(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    val isNode = state.feedbackKind == Feedback.KIND_NODE
    val relayReady = state.feedbackRelayUrls.isNotEmpty()
    val statusText = when {
        state.feedbackConfigLoading -> "正在读取匿名提交通道配置…"
        relayReady -> "匿名提交通道已就绪：不需要登录，不附带账号或设备标识"
        state.feedbackConfigLoaded -> "匿名中继尚未配置；可先用下面的复制、系统分享或 GitHub 提交"
        else -> "正在等待匿名提交通道配置，也可以直接使用下面的兜底方式"
    }
    Column {
        LedgerSectionLabel("01", "反馈与节点提交")
        LedgerCard {
            SettingsNote("不用登录 GitHub。匿名直发走仓库配置的中继服务；中继没配置或连不上时，内容还在，可以复制或调起系统分享。")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerChip(
                    label = "问题反馈",
                    selected = !isNode,
                    modifier = Modifier.weight(1f),
                    onClick = { vm.onFeedbackKindChange(Feedback.KIND_BUG) },
                )
                LedgerChip(
                    label = "新节点",
                    selected = isNode,
                    modifier = Modifier.weight(1f),
                    onClick = { vm.onFeedbackKindChange(Feedback.KIND_NODE) },
                )
            }
            Spacer(Modifier.height(8.dp))
            LedgerTextField(
                value = state.feedbackTitle,
                onValueChange = vm::onFeedbackTitleChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = if (isNode) "标题（可选，默认用节点地址）" else "标题，例如：下载中断后无法续传",
            )
            if (isNode) {
                Spacer(Modifier.height(6.dp))
                LedgerTextField(
                    value = state.feedbackNodeUrl,
                    onValueChange = vm::onFeedbackNodeUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "https://example.com",
                    mono = true,
                )
                Text(
                    "只接受 https 地址，不要带账号密码、查询串或锚点。",
                    color = p.muted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            LedgerTextField(
                value = state.feedbackContent,
                onValueChange = vm::onFeedbackContentChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = if (isNode) "节点支持哪些能力（release / raw / api），有没有使用限制" else "复现步骤、期望结果、实际结果，越具体越好",
                singleLine = false,
                maxLines = 8,
            )
            Spacer(Modifier.height(6.dp))
            LedgerTextField(
                value = state.feedbackContact,
                onValueChange = vm::onFeedbackContactChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = "联系方式（可选，邮箱或主页，方便回访）",
            )
            Spacer(Modifier.height(6.dp))
            Text(
                statusText,
                color = if (relayReady) p.green else p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                LedgerLink("复制内容", onClick = {
                    clipboard.setText(AnnotatedString(vm.feedbackShareText()))
                    vm.message("反馈内容已复制")
                })
                LedgerLink("系统分享", onClick = { vm.shareText(vm.feedbackShareText()) })
                LedgerLink("GitHub 提交 ↗", color = p.muted, onClick = { vm.openInBrowser(vm.feedbackIssueUrl()) })
            }
            state.feedbackError?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = p.red, fontSize = 10.sp, lineHeight = 14.sp)
            }
            if (state.feedbackSubmitted) {
                Spacer(Modifier.height(6.dp))
                Text("已匿名提交，维护者会在仓库 Issue 里处理。", color = p.green, fontSize = 11.sp, lineHeight = 15.sp)
                state.feedbackResultUrl?.takeIf { it.startsWith("https://") }?.let { url ->
                    Spacer(Modifier.height(2.dp))
                    LedgerLink("查看提交结果 ↗", onClick = { vm.openInBrowser(url) })
                }
                Spacer(Modifier.height(2.dp))
                LedgerLink("再写一条", color = p.muted, onClick = vm::resetFeedbackForm)
            } else {
                Spacer(Modifier.height(6.dp))
                LedgerButton(
                    text = when {
                        state.feedbackConfigLoading -> "读取通道配置中…"
                        state.feedbackSending -> "提交中…"
                        isNode -> if (relayReady) "匿名提交新节点" else "提交新节点"
                        else -> if (relayReady) "匿名提交反馈" else "提交反馈"
                    },
                    onClick = vm::submitFeedback,
                    enabled = !state.feedbackSending && !state.feedbackConfigLoading,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "提交只附带当前版本、Android API 和 ABI，用于定位问题；不读取通讯录、不采集设备标识，也不上传日志。",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun AppUpdateSection(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val update = state.updateInfo
    val newer = update != null && GitHubApi.isNewerVersion(update.version, state.appVersion)
    val digestReady = update != null && UpdatePolicy.canAutoInstall(update)
    LedgerCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "当前版本 v${state.appVersion.ifBlank { "未知" }} · build ${state.appVersionCode}",
                    color = p.text,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    when {
                        state.updateChecking -> "正在检查最新 Release…"
                        update == null -> "启动静默检查 + 后台每 12 小时检查 GitHub Release"
                        newer -> "发现新版本 ${update.tagName}"
                        else -> "当前已是最新版本（最新 ${update.tagName}）"
                    },
                    color = if (newer) p.blue else p.muted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                state.updateLastAttemptAt?.let {
                    Text(
                        "上次检查：${fmtTime(it)} · ${state.updateLastResult ?: "已完成"}",
                        color = p.muted,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                }
            }
            LedgerLink(
                if (state.updateChecking) "检查中…" else "检查更新",
                enabled = !state.updateChecking,
                onClick = vm::checkAppUpdate,
            )
        }
        (state.updateError ?: state.updateLastError)?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = p.red, fontSize = 10.sp, lineHeight = 14.sp)
        }
        if (newer && update != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                "${update.assetName} · ${fmtBytes(update.assetSize)}" +
                    if (digestReady) " · 带 SHA-256 发布摘要" else " · 无发布摘要",
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 9.sp,
                lineHeight = 13.sp,
            )
            update.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                Spacer(Modifier.height(4.dp))
                TranslatableText(
                    text = notes.take(1200),
                    state = state,
                    vm = vm,
                    color = p.text,
                    fontSize = 10,
                    lineHeight = 15,
                    maxLines = 6,
                    compact = true,
                )
            }
            Spacer(Modifier.height(4.dp))
            val downloading = state.downloading && state.downloadQueue.any { it.url == update.downloadUrl && it.status == "running" }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LedgerLink(
                    when {
                        !digestReady -> "缺少 SHA-256 摘要"
                        downloading -> "下载中…"
                        else -> "下载更新并打开系统安装器"
                    },
                    enabled = digestReady && !downloading,
                    onClick = vm::downloadAppUpdate,
                )
                update.htmlUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    LedgerLink("在 GitHub 查看 ↗", color = p.muted, onClick = { vm.openInBrowser(url) })
                }
            }
            Text(
                if (digestReady) "更新包走同一套节点选路与下载队列，完成后实算 SHA-256 并对照发布摘要，再交给系统安装器确认。"
                else "GitHub Release 未提供 SHA-256 摘要，已停用应用内自动更新；请到 GitHub 版本页手动下载并核对。",
                color = p.muted,
                fontSize = 9.sp,
                lineHeight = 13.sp,
            )
        }
    }
}

@Composable
private fun FavoriteRow(index: Int, fav: Favorite, vm: MainViewModel) {
    val p = LocalLedger.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            "%02d".format(index + 1),
            modifier = Modifier.width(26.dp),
            color = p.muted,
            fontFamily = LedgerMono,
            fontSize = 10.sp,
        )
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    if (fav.isAuthor) vm.openAuthor(fav.name) else vm.openRepo(fav.name)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    fav.name,
                    modifier = Modifier.weight(1f),
                    color = p.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                SquareTag(if (fav.isAuthor) "作者" else "项目", p.muted)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (fav.isAuthor) "作者 · 新仓库另记" else "项目 · 新 tag 与 Release 分开标记",
                color = p.muted,
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (text, color) = when {
                    fav.updates.isNotEmpty() ->
                        ("有更新：" + fav.updates.joinToString("、")) to p.blue
                    fav.error != null -> fav.error.orEmpty() to p.red
                    fav.checkedAt > 0 -> "暂未发现新 tag 或 Release" to p.muted
                    else -> "还没检查过" to p.muted
                }
                Text(
                    text,
                    modifier = Modifier.weight(1f),
                    color = color,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (fav.checkedAt > 0) {
                Spacer(Modifier.height(1.dp))
                Text(
                    "上次检查 ${fmtTime(fav.checkedAt)}" +
                        (fav.knownTag?.let { " · tag $it" } ?: "") +
                        (if (!fav.isAuthor) fav.knownReleaseTag?.let { " · Release $it" } ?: "" else ""),
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LedgerLink("打开 ↗", onClick = {
                    if (fav.isAuthor) vm.openAuthor(fav.name) else vm.openRepo(fav.name)
                })
                LedgerLink("取消收藏", color = p.muted, onClick = { vm.removeFavorite(fav.key) })
            }
        }
    }
}

// ---------- 节点 ----------

@Composable
private fun NodesScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    var commandNode by remember { mutableStateOf<NodeRow?>(null) }
    val clipboard = LocalClipboardManager.current
    val scoreOf: (NodeRow) -> Long = { r -> probeScore(ProbeRank(r.ok == true, r.latencyMs, r.speedBytesPerSec)) }
    val sorted = remember(state.nodes, state.nodeSort) {
        val by = when (state.nodeSort) {
            "snapshot" -> compareBy<NodeRow>(
                { when (it.ok) { true -> 0; null -> 1; else -> 2 } },
                { it.poolLatencyMs ?: Int.MAX_VALUE },
            )
            "local" -> compareBy<NodeRow>(
                { when (it.ok) { true -> 0; null -> 1; else -> 2 } },
                { it.latencyMs ?: Int.MAX_VALUE },
            )
            "speed" -> compareBy<NodeRow>(
                { when (it.ok) { true -> 0; null -> 1; else -> 2 } },
                { if ((it.speedBytesPerSec ?: 0L) > 0L) -it.speedBytesPerSec!! else Long.MAX_VALUE },
                { it.latencyMs ?: Int.MAX_VALUE },
            )
            else -> compareBy<NodeRow>(
                { when (it.ok) { true -> 0; null -> 1; else -> 2 } },
                { probeScore(ProbeRank(it.ok == true, it.latencyMs, it.speedBytesPerSec)) },
            )
        }
        state.nodes.sortedWith(by)
    }
    val okRows = sorted.filter { it.ok == true }
    val failRows = sorted.filter { it.ok == false }
    val untested = sorted.filter { it.ok == null }
    val commandReady: (NodeRow) -> Boolean = { r ->
        r.capabilities.isEmpty() || r.capabilities.any { it == "raw" || it == "release" || it == "clone" }
    }
    val bestNode = okRows.filter(commandReady).minByOrNull { scoreOf(it) }
        ?: untested.filter(commandReady).minByOrNull { it.poolLatencyMs ?: Int.MAX_VALUE }
        ?: sorted.firstOrNull(commandReady)
    val caps = sorted.flatMap { it.capabilities }.distinct().sorted()
    val rankOf = HashMap<String, Int>()
    okRows.forEachIndexed { index, row -> rankOf[row.id] = index + 1 }
    // 「首选」只认本机实测综合分（延迟 + 512KB 传输），不跟着筛选或手动排序换人
    val preferredId = remember(state.nodes) {
        state.nodes
            .filter { it.ok == true && it.latencyMs != null }
            .minByOrNull { scoreOf(it) }
            ?.id
    }
    val preferredReason = okRows.firstOrNull { it.id == preferredId }?.let { r ->
        if ((r.speedBytesPerSec ?: 0L) > 0L) "延迟 ${r.latencyMs}ms + ${fmtSpeed(r.speedBytesPerSec!!)}"
        else "延迟 ${r.latencyMs}ms 最低（未测到速度）"
    }
    val sortedSpeed = remember(state.nodes) {
        state.nodes.mapNotNull { it.speedBytesPerSec }.filter { it > 0 }
    }
    val avgSpeed = if (sortedSpeed.isEmpty()) 0L else sortedSpeed.sum() / sortedSpeed.size

    val query = state.nodeQuery.trim()
    val shown = sorted.filter { row ->
        val byState = when (state.nodeFilter) {
            "ok" -> row.ok == true
            "fail" -> row.ok == false
            "untested" -> row.ok == null
            else -> true
        }
        val byCap = state.nodeCap == null || state.nodeCap in row.capabilities
        val byQuery = query.isEmpty() || row.id.contains(query, true) || row.url.contains(query, true)
        byState && byCap && byQuery
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                LedgerScreenHeading("节点池", 4, "NODE POOL / 快照 + 本机实测")
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        okRows.size.toString(),
                        color = p.text,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 44.sp,
                    )
                    Text(
                        "/ ${sorted.size}",
                        modifier = Modifier.padding(start = 5.dp, top = 16.dp),
                        color = p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        val rs = state.refreshStatus
                        Text(
                            "快照 ${state.dataUpdatedAt?.let { fmtTime(it) } ?: "未刷新"}",
                            color = p.muted,
                            fontFamily = LedgerMono,
                            fontSize = 10.sp,
                        )
                        Text(
                            "本机测速 ${state.lastProbeAt?.let { fmtTime(it) } ?: "未测"}" +
                                if (avgSpeed > 0) " · 均速 ${fmtSpeed(avgSpeed)}" else "",
                            color = p.muted,
                            fontFamily = LedgerMono,
                            fontSize = 10.sp,
                        )
                        // 与 PoolRefresh.TTL_HOURS / PoolRefreshScheduler.INTERVAL_HOURS 保持一致
                        val scheduleText = when {
                            rs.registered == true -> "后台刷新已登记 · 下次 " + (rs.nextAt?.let { fmtTime(it) } ?: "待系统排程")
                            rs.error != null -> "后台刷新登记失败：${rs.error}"
                            else -> "后台刷新未登记"
                        }
                        Text(
                            scheduleText,
                            color = if (rs.registered != true && rs.error != null) p.red else p.muted,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (rs.registered == true && !rs.error.isNullOrBlank()) {
                            Text(
                                "提示：${rs.error}",
                                color = p.blue,
                                fontSize = 9.sp,
                                lineHeight = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (rs.registered != true) {
                            LedgerLink("重试登记后台刷新", onClick = vm::rescheduleRefresh)
                        }
                        rs.lastRunAt?.let { at ->
                            Text(
                                "上次后台运行 ${fmtTime(at)} · ${rs.lastResult ?: "无结果"}",
                                color = p.muted,
                                fontFamily = LedgerMono,
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (state.dataStale) {
                            Text("数据已过期", color = p.red, fontSize = 10.sp)
                        }
                        Text(
                            "清单更新启用 Ed25519 验签 · 失败保留旧快照",
                            color = p.muted,
                            fontSize = 9.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    LedgerButton(
                        text = if (state.probing) "测速中" else "本机测速",
                        onClick = { vm.probe() },
                        enabled = !state.probing,
                        height = 44.dp,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LedgerLink(
                        if (state.refreshing) "刷新中…" else "刷新节点",
                        enabled = !state.refreshing,
                        onClick = vm::refreshPool,
                    )
                    if (state.probing) {
                        Spacer(Modifier.width(14.dp))
                        LedgerLink("停止测速", color = p.red, onClick = vm::cancelProbe)
                    }
                    if (failRows.isNotEmpty() && !state.probing) {
                        Spacer(Modifier.width(14.dp))
                        LedgerLink("重测失败 ${failRows.size}", onClick = { vm.probe(failedOnly = true) })
                    }
                    Spacer(Modifier.width(14.dp))
                    LedgerLink(
                        if (state.probeLowData) "省流测速：开" else "省流测速：关",
                        color = if (state.probeLowData) p.blue else p.muted,
                        onClick = { vm.setProbeLowData(!state.probeLowData) },
                    )
                    bestNode?.let { node ->
                        Spacer(Modifier.weight(1f))
                        LedgerLink("加速命令", onClick = { commandNode = node })
                    }
                }
                if (state.probing) {
                    if (state.probeTotal > 0) LedgerProgress(state.probeDone.toFloat() / state.probeTotal)
                    Spacer(Modifier.height(3.dp))
                    val remainNodes = (state.probeTotal - state.probeDone).coerceAtLeast(0)
                    val perNodeBytes = if (state.probeLowData) 64L else 512L * 1024L + 64L
                    Text(
                        "测速中 ${state.probeDone}/${state.probeTotal} · 每节点 64B 校验" +
                            (if (state.probeLowData) "" else " + 512KB 吞吐") +
                            " · 峰值流量约 ${fmtBytes(state.probeTotal * perNodeBytes)}" +
                            if (remainNodes > 0) " · 进度会保留已测结果" else "",
                        color = p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                }
                preferredReason?.let {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "首选 ${preferredId ?: "—"}：$it",
                        color = p.muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                StatusStrip(sorted)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendItem(p.green, "通过 ${okRows.size}")
                    LegendItem(p.red, "失败 ${failRows.size}")
                    LegendItem(p.line, "未测 ${untested.size}")
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "能力矩阵：" + (if (caps.isEmpty()) "未标注" else caps.joinToString(" · ") { capLabel(it) }) +
                        "；空白表示节点清单未声明能力，按全能力处理。",
                    color = p.muted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                LedgerDivider(color = p.line2)
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        LedgerChip("全部 ${sorted.size}", state.nodeFilter == "all") { vm.setNodeFilter("all") }
                    }
                    item {
                        LedgerChip("可用 ${okRows.size}", state.nodeFilter == "ok") { vm.setNodeFilter("ok") }
                    }
                    item {
                        LedgerChip("失败 ${failRows.size}", state.nodeFilter == "fail") { vm.setNodeFilter("fail") }
                    }
                    item {
                        LedgerChip("未测 ${untested.size}", state.nodeFilter == "untested") { vm.setNodeFilter("untested") }
                    }
                    if (caps.size > 1) {
                        items(caps) { cap ->
                            LedgerChip(
                                cap,
                                state.nodeCap == cap,
                            ) { vm.setNodeCap(if (state.nodeCap == cap) null else cap) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                LedgerTextField(
                    value = state.nodeQuery,
                    onValueChange = vm::setNodeQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "搜节点 id 或域名",
                    fontSize = 12,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SortCell("综合推荐", state.nodeSort == "score") { vm.setNodeSort("score") }
                    Spacer(Modifier.width(6.dp))
                    SortCell("本机延迟", state.nodeSort == "local") { vm.setNodeSort("local") }
                    Spacer(Modifier.width(6.dp))
                    SortCell("下载速度", state.nodeSort == "speed") { vm.setNodeSort("speed") }
                    Spacer(Modifier.width(6.dp))
                    SortCell("快照", state.nodeSort == "snapshot") { vm.setNodeSort("snapshot") }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    when (state.nodeSort) {
                        "local" -> "按本机实测延迟升序"
                        "speed" -> "按 512KB 样本吞吐从高到低"
                        "snapshot" -> "按节点清单快照延迟升序（非本机实测）"
                        else -> "综合推荐 = 延迟 + 512KB 传输耗时，越小越优先"
                    },
                    color = p.muted,
                    fontSize = 10.sp,
                    maxLines = 2,
                )
                if (state.nodeSort == "speed" && sortedSpeed.isEmpty()) {
                    Text("还没有速度样本，先跑一次本机测速", color = p.muted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("号", modifier = Modifier.width(26.dp), color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp)
                    Text("节点 / 综合分", modifier = Modifier.weight(1f), color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp)
                    Text("延迟 / 速度", modifier = Modifier.width(66.dp), color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp)
                    Text("能力", modifier = Modifier.width(84.dp), color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp)
                }
                LedgerDivider(color = p.frame)
            }
        }

        when {
            sorted.isEmpty() -> item {
                LedgerEmpty(
                    "没读到内置节点清单",
                    "重新装一次，或者检查 assets/bootstrap.json 有没有打进去",
                )
            }
            shown.isEmpty() -> item {
                LedgerEmpty("没有匹配的节点", "换个关键词，或者清掉上面的筛选")
            }
            else -> itemsIndexed(shown) { index, row ->
                NodeRow(
                    row = row,
                    rank = rankOf[row.id],
                    preferred = row.id == preferredId,
                    probing = state.probing,
                    onProbe = { vm.probe(singleId = row.id) },
                    showDivider = index < shown.lastIndex,
                )
            }
        }

        item {
            Text(
                if (state.probeLowData) "省流测速 = 64 字节延迟校验，不下载 512KB 吞吐样本；只用于本应用下载时挑节点，和当前链接无关。"
                else "本机测速 = 64 字节延迟校验 + 512KB Range 吞吐样本，用于给下载节点排序（不是带宽测速）；结果只用于本应用下载时挑节点，和当前链接无关。",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    }

    commandNode?.let { node ->
        val commands = remember(node.id, node.url, node.urlTemplate, node.capabilities) {
            NodeCommand.build(node.url, node.urlTemplate, node.capabilities)
        }
        AlertDialog(
            onDismissRequest = { commandNode = null },
            shape = RectangleShape,
            containerColor = p.panel,
            title = {
                Text(
                    if (node.id == preferredId) "加速命令 · 本机最快" else "加速命令 · ${node.id}",
                    color = p.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column {
                    Text(
                        "节点 ${node.id}；把 OWNER / REPO / REF / FILE 换成自己的项目就能用。",
                        color = p.muted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                    commands.forEach { cmd ->
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                cmd.label,
                                modifier = Modifier.weight(1f),
                                color = p.muted,
                                fontFamily = LedgerMono,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            LedgerLink("复制这条", onClick = {
                                clipboard.setText(AnnotatedString(cmd.text))
                                vm.message("已复制 ${cmd.label} 命令")
                            })
                        }
                        Text(
                            cmd.text,
                            color = p.text,
                            fontFamily = LedgerMono,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    }
                    if (commands.isEmpty()) {
                        Text("这个节点缺少可用能力，生成不了命令", color = p.muted, fontSize = 10.sp)
                    }
                }
            },
            confirmButton = {
                LedgerLink("复制全部", enabled = commands.isNotEmpty(), onClick = {
                    clipboard.setText(AnnotatedString(commands.joinToString("\n") { it.text }))
                    vm.message("加速命令已复制")
                })
            },
            dismissButton = {
                LedgerLink("关闭", color = p.muted, onClick = { commandNode = null })
            },
        )
    }
}

@Composable
private fun StatusStrip(rows: List<NodeRow>) {
    val p = LocalLedger.current
    Row(
        modifier = Modifier.fillMaxWidth().height(8.dp).border(1.dp, p.frame),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxHeight().background(p.bg2))
        } else {
            rows.forEach { row ->
                val color = when (row.ok) {
                    true -> p.green
                    false -> p.red
                    null -> p.line2
                }
                Box(Modifier.weight(1f).fillMaxHeight().background(color))
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    val p = LocalLedger.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).background(color))
        Text(label, color = p.muted, fontSize = 10.sp)
    }
}

@Composable
private fun SortCell(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalLedger.current
    Box(
        modifier = Modifier
            .height(38.dp)
            .background(if (selected) p.solid else Color.Transparent)
            .border(1.dp, if (selected) p.solid else p.frame)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) p.accentOnSolid else p.muted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun NodeRow(
    row: NodeRow,
    rank: Int?,
    preferred: Boolean,
    probing: Boolean,
    onProbe: () -> Unit,
    showDivider: Boolean,
) {
    val p = LocalLedger.current
    val failed = row.ok == false
    val score = if (row.ok == true) probeScore(ProbeRank(true, row.latencyMs, row.speedBytesPerSec)) else null
    val bg = when {
        failed -> p.errorBg
        preferred -> p.amberSoft
        else -> Color.Transparent
    }
    val barColor = when {
        failed -> p.red
        preferred -> p.frame
        else -> Color.Transparent
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .drawBehind {
                if (barColor != Color.Transparent) {
                    drawRect(barColor, size = Size(2.dp.toPx(), size.height))
                }
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                rank?.let { "%02d".format(it) } ?: "—",
                modifier = Modifier.width(24.dp),
                color = if (failed) p.red else p.muted,
                fontFamily = LedgerMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        row.id,
                        modifier = Modifier.weight(1f, fill = false),
                        color = if (failed) p.red else p.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (preferred) {
                        Spacer(Modifier.width(5.dp))
                        Row(
                            modifier = Modifier.background(p.solid).padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MirrorMark(size = 7.dp)
                            Spacer(Modifier.width(3.dp))
                            Text("首选", color = p.accentOnSolid, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(1.dp))
                Text(
                    buildString {
                        append("快照 ${row.poolLatencyMs?.let { "${it}ms" } ?: "—"}")
                        score?.let { append(" · 综合 $it") }
                        row.measuredAt?.let { append(" · ${fmtTime(it)}") }
                    },
                    color = if (failed) p.red.copy(alpha = 0.85f) else p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    failed -> {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            ProbeFailure.label(row.error),
                            color = p.red,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    row.speedError != null -> {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            "吞吐未测到：${ProbeFailure.label(row.speedError)}",
                            color = p.muted,
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(1.dp))
                LedgerLink(if (probing) "测速中" else "补测此节点", enabled = !probing, onClick = onProbe)
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.width(66.dp), horizontalAlignment = Alignment.End) {
                Text(
                    row.latencyMs?.let { "$it ms" } ?: if (failed) "失败" else "—",
                    color = if (failed) p.red else p.text,
                    fontFamily = LedgerMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    row.speedBytesPerSec?.takeIf { it > 0 }?.let { fmtSpeed(it) } ?: "—",
                    color = if (row.ok == true && (row.speedBytesPerSec ?: 0) > 0) p.text else p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    when {
                        row.ok == null -> "未测"
                        row.ok == false -> "失败"
                        row.speedBytesPerSec != null && row.speedBytesPerSec > 0 -> "512KB 样本"
                        row.speedError != null -> "无速度"
                        else -> "延迟"
                    },
                    color = when (row.ok) {
                        true -> p.green
                        false -> p.red
                        null -> p.muted
                    },
                    fontSize = 8.sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(6.dp))
            CapabilityMatrix(row.capabilities, Modifier.width(84.dp))
        }
        if (showDivider) LedgerDivider(Modifier.padding(horizontal = 16.dp))
    }
}

// ---------- 作者仓库列表 ----------

@Composable
private fun AuthorScreen(author: AuthorView, state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    BackHandler { vm.closeAuthor() }
    val p = LocalLedger.current
    Scaffold(
        topBar = {
            LedgerSubTopBar(
                backLabel = "返回",
                onBack = vm::closeAuthor,
                actionLabel = "在 GitHub 打开 ↗",
                onAction = { vm.openInBrowser("https://github.com/${author.name}") },
            )
        },
        snackbarHost = { LedgerSnackbarHost(snackbar) },
        containerColor = p.bg,
    ) { padding ->
        AuthorContent(author, state, vm, Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
private fun AuthorContent(author: AuthorView, state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    if (author.loading) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = p.text)
                Text("正在拉作者资料和仓库列表…", color = p.muted, fontSize = 11.sp)
            }
        }
        return
    }
    val filtered = when (state.authorKind) {
        "origin" -> author.repos.filterNot { it.isFork }
        "fork" -> author.repos.filter { it.isFork }
        else -> author.repos
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item { AuthorHeader(author, state, vm) }
        when {
            author.error != null -> item {
                LedgerEmpty(
                    "没拉到仓库列表",
                    author.error.ifBlank { "接口请求失败或限流" },
                    "重试",
                ) { vm.openAuthor(author.name) }
            }
            author.repos.isEmpty() -> item {
                LedgerEmpty(
                    "这个作者没有公开仓库",
                    "接口是通的，只是 ${author.name} 名下没有公开仓库或全部是私有仓库",
                )
            }
            else -> {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        buildString {
                            append("共 ${author.repos.size} 个仓库，按最近提交排序")
                            if (author.truncated) append("；只显示前 ${author.repos.size} 个")
                        },
                        color = p.muted,
                        fontSize = 10.sp,
                    )
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    val origin = author.repos.count { !it.isFork }
                    val forks = author.repos.count { it.isFork }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            LedgerChip("全部 ${author.repos.size}", state.authorKind == "all") { vm.setAuthorKind("all") }
                        }
                        item {
                            LedgerChip("非 fork $origin", state.authorKind == "origin") { vm.setAuthorKind("origin") }
                        }
                        item {
                            LedgerChip("fork $forks", state.authorKind == "fork") { vm.setAuthorKind("fork") }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    LedgerDivider(color = p.frame)
                }
                itemsIndexed(filtered) { index, repo ->
                    RepoRow(
                        index = index,
                        repo = repo,
                        state = state,
                        vm = vm,
                        showDivider = index < filtered.lastIndex,
                        onClick = { vm.openRepo(repo.fullName) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthorHeader(author: AuthorView, state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val profile = author.profile
    val displayName = profile?.name?.takeIf { it.isNotBlank() } ?: author.name
    val login = profile?.login?.takeIf { it.isNotBlank() } ?: author.name
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MirrorAvatar(url = profile?.avatarUrl, name = displayName, size = 64.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    displayName,
                    color = p.text,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 29.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "@$login",
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        profile?.bio?.takeIf { it.isNotBlank() }?.let { bio ->
            Spacer(Modifier.height(8.dp))
            TranslatableText(
                text = bio,
                state = state,
                vm = vm,
                color = p.text,
                fontSize = 12,
                lineHeight = 17,
                maxLines = 5,
            )
        }
        Spacer(Modifier.height(8.dp))
        LedgerDivider(color = p.frame)
    }
}

@Composable
private fun RepoRow(
    index: Int,
    repo: GitHubApi.RepoItem,
    state: UiState,
    vm: MainViewModel,
    showDivider: Boolean,
    showFullName: Boolean = false,
    onClick: () -> Unit,
) {
    val p = LocalLedger.current
    val name = if (showFullName) repo.fullName else repo.fullName.substringAfter('/')
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                "%02d".format(index + 1),
                modifier = Modifier.width(26.dp),
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 10.sp,
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        modifier = Modifier.weight(1f),
                        color = p.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (repo.isFork) SquareTag("fork", p.blue)
                        if (repo.archived) SquareTag("归档", p.muted)
                        if (repo.isPrivate) SquareTag("私有", p.red)
                    }
                }
                repo.description?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(3.dp))
                    TranslatableText(
                        text = it,
                        state = state,
                        vm = vm,
                        color = p.muted,
                        fontSize = 11,
                        lineHeight = 15,
                        maxLines = 2,
                        compact = true,
                    )
                }
                if (repo.topics.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        repo.topics.take(4).joinToString("  ") { "#$it" },
                        color = p.blue,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    repo.language?.let { language ->
                        Box(Modifier.size(6.dp).background(languageColor(language)))
                        Spacer(Modifier.width(4.dp))
                        Text(language, color = p.muted, fontSize = 10.sp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        buildString {
                            append("★ ${fmtCount(repo.stars)}")
                            if (repo.forks > 0) append(" · fork ${fmtCount(repo.forks)}")
                            append(" · 更新 ${repo.pushedAt?.take(10) ?: "—"}")
                        },
                        color = p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (showDivider) LedgerDivider()
    }
}

// ---------- 仓库版本页 ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RepoScreen(repo: RepoView, state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    BackHandler { vm.closeRepo() }
    val p = LocalLedger.current
    Scaffold(
        topBar = {
            LedgerSubTopBar(
                backLabel = "仓库",
                onBack = vm::closeRepo,
                actionLabel = "在 GitHub 打开 ↗",
                onAction = { vm.openInBrowser("https://github.com/${repo.fullName}") },
            )
        },
        snackbarHost = { LedgerSnackbarHost(snackbar) },
        containerColor = p.bg,
    ) { padding ->
        if (repo.loading) {
            Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = p.text)
                    Text("正在拉仓库资料和版本列表…", color = p.muted, fontSize = 11.sp)
                }
            }
        } else if (repo.privateBlocked) {
            Box(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                LedgerEmpty(
                    "私有仓库暂不支持",
                    "当前版本只展示公开仓库。私有仓库的简介、Release 和文件不会加载，也不会经过加速节点。",
                    "返回",
                ) { vm.closeRepo() }
            }
        } else {
            val shown = VersionFilter.apply(repo.versions, state.repoQuery, state.repoKind)
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item { RepoHeader(repo, state, vm) }
                repo.info?.let { info ->
                    item { Spacer(Modifier.height(6.dp)) }
                    item { RepoMetaBlock(repo, info, state, vm) }
                }
                repo.readme?.takeIf { it.isNotBlank() }?.let { readme ->
                    item { Spacer(Modifier.height(10.dp)) }
                    item { RepoReadmeBlock(readme, state, vm) }
                }
                if (repo.versions.isEmpty()) {
                    item {
                        LedgerEmpty(
                            "没有版本可下",
                            repo.error ?: "这个项目还没发布过 Release，也没打过 tag",
                            "重试",
                        ) { vm.retryRepo() }
                    }
                } else {
                    stickyHeader {
                        Column(Modifier.fillMaxWidth().background(p.bg)) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    "版本 ${repo.versions.size}",
                                    modifier = Modifier.weight(1f),
                                    color = p.text,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                )
                                if (shown.size != repo.versions.size) {
                                    Text(
                                        "筛出 ${shown.size}",
                                        color = p.muted,
                                        fontFamily = LedgerMono,
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            RepoFilters(repo, state, vm)
                            Spacer(Modifier.height(6.dp))
                            LedgerDivider(color = p.frame)
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                shown.size != repo.versions.size ->
                                    "筛出 ${shown.size} / 共 ${repo.versions.size} 个版本"
                                repo.versionsTruncated ->
                                    "版本 ${repo.versions.size} 个 · 后面可能还有，完整列表去浏览器看"
                                else ->
                                    "版本 ${repo.versions.size} 个 · 点开展开资产，只有 tag 的版本只提供源码包"
                            },
                            color = p.muted,
                            fontSize = 10.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    if (shown.isEmpty()) {
                        item {
                            LedgerEmpty("没有匹配的版本", "换个版本号或者切回全部")
                        }
                    } else {
                        itemsIndexed(shown) { index, v ->
                            VersionCard(
                                v = v,
                                state = state,
                                vm = vm,
                                defaultExpanded = index == 0,
                                isLatest = index == 0,
                                showDivider = index < shown.lastIndex,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoHeader(repo: RepoView, state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val owner = repo.fullName.substringBefore('/')
    val name = repo.fullName.substringAfter('/')
    val info = repo.info
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$owner /",
                modifier = Modifier.weight(1f),
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp,
            )
            if (info?.archived == true) SquareTag("已归档", p.amber)
            if (info?.isPrivate == true) {
                Spacer(Modifier.width(4.dp))
                SquareTag("私有", p.red)
            }
        }
        Text(
            name,
            color = p.text,
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 36.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        info?.description?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(4.dp))
            TranslatableText(
                text = it,
                state = state,
                vm = vm,
                color = p.text,
                fontSize = 13,
                lineHeight = 19,
            )
        }
        if (info?.isFork == true) {
            Spacer(Modifier.height(5.dp))
            Text(
                info.parentFullName?.takeIf { it.isNotBlank() }?.let { "Fork 自 $it" } ?: "Fork 仓库",
                color = p.blue,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        if (!info?.topics.isNullOrEmpty()) {
            Spacer(Modifier.height(5.dp))
            Text(
                info?.topics.orEmpty().take(10).joinToString("  ") { "#$it" },
                color = p.blue,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        LedgerDivider(color = p.frame)
    }
}

@Composable
private fun RepoReadmeBlock(readme: String, state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    var expanded by remember(readme) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        LedgerSectionLabel("README", "来自默认分支，只读摘要")
        LedgerCard {
            TranslatableText(
                text = readme,
                state = state,
                vm = vm,
                color = p.text,
                fontSize = 11,
                lineHeight = 17,
                maxLines = if (expanded) Int.MAX_VALUE else 8,
            )
            if (readme.length > 260) {
                Spacer(Modifier.height(2.dp))
                LedgerLink(if (expanded) "收起 README" else "展开 README", onClick = { expanded = !expanded })
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun RepoMetaBlock(repo: RepoView, info: GitHubApi.RepoInfo, state: UiState, vm: MainViewModel) {
    val favorited = state.favorites.any { it.key == "repo:${repo.fullName}" }
    val owner = repo.fullName.substringBefore('/')
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        RepoMetaGrid(info)
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LedgerButton(
                text = if (favorited) "已收藏" else "收藏",
                onClick = { vm.toggleRepoFavorite(repo.fullName) },
                height = 42.dp,
            )
            LedgerLink("在浏览器打开 ↗", onClick = { vm.openInBrowser("https://github.com/${repo.fullName}") })
            info.homepage?.takeIf { it.isNotBlank() }?.let { home ->
                val url = if (home.startsWith("http://") || home.startsWith("https://")) home else "https://$home"
                LedgerLink("项目主页 ↗", onClick = { vm.openInBrowser(url) })
            }
        }
        LedgerLink(
            "作者 $owner · 看他的其他仓库 ↗",
            onClick = { vm.openAuthor(owner) },
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun RepoMetaGrid(info: GitHubApi.RepoInfo) {
    val p = LocalLedger.current
    val license = info.license?.takeIf { it.isNotBlank() && it != "NOASSERTION" } ?: "—"
    Column(Modifier.fillMaxWidth().border(1.dp, p.line2)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            MetaCell("语言", info.language ?: "—", if (info.language != null) p.blue else p.muted)
            MetaVLine()
            MetaCell("许可证", license)
            MetaVLine()
            MetaCell("星标", "★ ${fmtCount(info.stars)}")
        }
        LedgerDivider(color = p.line2)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            MetaCell("Fork", fmtCount(info.forks))
            MetaVLine()
            MetaCell("Issue", fmtCount(info.openIssues))
            MetaVLine()
            MetaCell("最近提交", info.pushedAt?.take(10) ?: "—")
        }
    }
}

@Composable
private fun RowScope.MetaCell(label: String, value: String, valueColor: Color? = null) {
    val p = LocalLedger.current
    Column(
        Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, color = p.muted, fontSize = 9.sp)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            color = valueColor ?: p.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MetaVLine() {
    val p = LocalLedger.current
    Box(Modifier.width(1.dp).fillMaxHeight().background(p.line2))
}

@Composable
private fun RepoFilters(repo: RepoView, state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val total = repo.versions.size
    val stable = repo.versions.count { it.fromRelease && !it.prerelease }
    val pre = repo.versions.count { it.prerelease }
    val tags = repo.versions.count { !it.fromRelease }
    val allAssets = repo.versions.flatMap { it.assets }
    val platforms = AssetGroup.platforms(allAssets)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (platforms.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    LedgerChip("全平台", state.repoAssetPlatform == null) { vm.setRepoAssetPlatform(null) }
                }
                items(platforms) { platform ->
                    val count = allAssets.count { AssetGroup.kindOf(it.name) == platform }
                    LedgerChip("$platform $count", state.repoAssetPlatform == platform) {
                        vm.setRepoAssetPlatform(if (state.repoAssetPlatform == platform) null else platform)
                    }
                }
            }
        }
        if (state.deviceAbis.isNotEmpty()) {
            Text(
                "本机 ABI：${state.deviceAbis.joinToString(" / ")}；文件名带匹配 ABI 的资产会置顶并标「推荐」",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                LedgerChip("全部 $total", state.repoKind == VersionFilter.ALL) { vm.setRepoKind(VersionFilter.ALL) }
            }
            item {
                LedgerChip("正式版 $stable", state.repoKind == VersionFilter.RELEASE) { vm.setRepoKind(VersionFilter.RELEASE) }
            }
            item {
                LedgerChip("预发布 $pre", state.repoKind == VersionFilter.PRERELEASE) { vm.setRepoKind(VersionFilter.PRERELEASE) }
            }
            item {
                LedgerChip("仅 tag $tags", state.repoKind == VersionFilter.TAG) { vm.setRepoKind(VersionFilter.TAG) }
            }
        }
        LedgerTextField(
            value = state.repoQuery,
            onValueChange = vm::onRepoQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = "搜版本号，比如 v0.1 或 data",
            fontSize = 12,
        )
    }
}

@Composable
private fun VersionCard(
    v: GitHubApi.VersionEntry,
    state: UiState,
    vm: MainViewModel,
    defaultExpanded: Boolean,
    isLatest: Boolean,
    showDivider: Boolean,
) {
    val p = LocalLedger.current
    var expanded by remember(v.tag) { mutableStateOf(defaultExpanded) }
    var folded by remember(v.tag) { mutableStateOf(setOf<String>()) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        v.tag,
                        modifier = Modifier.weight(1f),
                        color = p.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isLatest) {
                        Spacer(Modifier.width(6.dp))
                        SquareTag("最新", p.amber, filled = true)
                    }
                    Spacer(Modifier.width(6.dp))
                    VersionBadge(v)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        v.publishedAt?.take(10) ?: if (v.fromRelease) "—" else "仅 tag",
                        color = p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        buildString {
                            if (v.assets.isNotEmpty()) append("${v.assets.size} 个文件") else if (v.fromRelease) append("没有挂文件") else append("仅 tag，仅提供源码包")
                        },
                        modifier = Modifier.weight(1f),
                        color = p.muted,
                        fontSize = 10.sp,
                    )
                    Text(if (expanded) "↑" else "↓", color = p.muted, fontSize = 12.sp)
                }
            }
        }
        if (expanded) {
            ReleaseNotes(v, state, vm)
            val platform = state.repoAssetPlatform
            val filteredAssets = if (platform == null) v.assets else v.assets.filter { AssetGroup.kindOf(it.name) == platform }
            val recommended = remember(v.assets, state.deviceAbis) {
                AssetGroup.recommendedNames(v.assets, state.deviceAbis)
            }
            if (v.assets.isNotEmpty() && filteredAssets.isEmpty()) {
                Text(
                    "这个版本没有 ${platform ?: ""} 文件，换个平台或切回全平台",
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = p.muted,
                    fontSize = 11.sp,
                )
            }
            val sections = AssetGroup.group(filteredAssets)
            val showHeaders = sections.size > 1
            sections.forEach { section ->
                val isFolded = showHeaders && section.label in folded
                if (showHeaders) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                folded = if (isFolded) folded - section.label else folded + section.label
                            }
                            .padding(top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${section.label} · ${section.assets.size}",
                            modifier = Modifier.weight(1f),
                            color = p.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(if (isFolded) "＋" else "－", color = p.muted, fontSize = 12.sp)
                    }
                }
                if (!isFolded) {
                    val ordered = section.assets.sortedByDescending { it.name in recommended }
                    ordered.forEach { asset ->
                        LedgerDivider(color = p.line2)
                        AssetRow(
                            asset = asset,
                            recommended = asset.name in recommended,
                            enabled = true,
                        ) {
                            vm.downloadAsset(asset.downloadUrl, asset.name, asset.digest, asset.size)
                        }
                    }
                }
            }
            LedgerDivider(color = p.line2)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Text("源码包", modifier = Modifier.weight(1f), color = p.muted, fontSize = 11.sp)
                LedgerLink(
                    ".zip",
                    onClick = { vm.downloadAsset(v.sourceZip, "${v.tag}.zip") },
                )
                Spacer(Modifier.width(10.dp))
                LedgerLink(
                    ".tar.gz",
                    onClick = { vm.downloadAsset(v.sourceTar, "${v.tag}.tar.gz") },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        if (showDivider) LedgerDivider(color = p.frame)
    }
}

@Composable
private fun AssetRow(
    asset: GitHubApi.ReleaseAsset,
    recommended: Boolean,
    enabled: Boolean,
    onDownload: () -> Unit,
) {
    val p = LocalLedger.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    asset.name,
                    modifier = Modifier.weight(1f, fill = false),
                    color = p.text,
                    fontFamily = LedgerMono,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (recommended) {
                    Spacer(Modifier.width(5.dp))
                    SquareTag("推荐", p.amber, filled = true)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                listOfNotNull(fmtBytes(asset.size), AssetGroup.abiOf(asset.name), AssetGroup.kindOf(asset.name)).joinToString(" · "),
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 10.sp,
            )
        }
        Spacer(Modifier.width(8.dp))
        LedgerButton("下载", onDownload, enabled = enabled, height = 40.dp)
    }
}

@Composable
private fun ReleaseNotes(v: GitHubApi.VersionEntry, state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val notes = v.notes?.let { Notes.plain(it) }?.takeIf { it.isNotEmpty() } ?: return
    var open by remember(v.tag) { mutableStateOf(false) }
    val long = notes.length > 200 || notes.count { it == '\n' } >= 4
    TranslatableText(
        text = notes,
        state = state,
        vm = vm,
        color = p.muted,
        fontSize = 11,
        lineHeight = 16,
        maxLines = if (open) Int.MAX_VALUE else 4,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (long) {
            LedgerLink(if (open) "收起日志" else "展开日志", onClick = { open = !open })
        }
        Spacer(Modifier.weight(1f))
        v.releaseUrl?.let { url ->
            LedgerLink("浏览器打开", onClick = { vm.openInBrowser(url) })
        }
    }
}

@Composable
private fun VersionBadge(v: GitHubApi.VersionEntry) {
    val p = LocalLedger.current
    when {
        v.prerelease -> SquareTag("预发布", p.amber, filled = true)
        v.fromRelease -> SquareTag("正式版", p.green)
        else -> SquareTag("tag", p.muted)
    }
}

// ---------- 工具 ----------

private fun kindLabel(kind: GitHubUrl.Kind): String = when (kind) {
    GitHubUrl.Kind.RELEASE -> "Release 产物"
    GitHubUrl.Kind.RELEASE_PAGE -> "Release 页面"
    GitHubUrl.Kind.ARCHIVE -> "源码包"
    GitHubUrl.Kind.RAW -> "raw 文件"
    GitHubUrl.Kind.BLOB -> "blob 文件"
    GitHubUrl.Kind.REPO -> "仓库地址"
    GitHubUrl.Kind.AUTHOR -> "作者主页"
    GitHubUrl.Kind.UNKNOWN -> "未识别"
}

private fun repoOfUrl(url: GitHubUrl?): String {
    if (url == null) return ""
    return if (url.repo.isBlank()) url.owner else "${url.owner}/${url.repo}"
}

private fun languageColor(language: String): Color = when (language.lowercase()) {
    "kotlin" -> Color(0xFFA97BFF)
    "java" -> Color(0xFFB07219)
    "c" -> Color(0xFF555555)
    "c++" -> Color(0xFFF34B7D)
    "c#" -> Color(0xFF178600)
    "python" -> Color(0xFF3572A5)
    "javascript" -> Color(0xFFF1E05A)
    "typescript" -> Color(0xFF3178C6)
    "rust" -> Color(0xFFDEA584)
    "go" -> Color(0xFF00ADD8)
    "shell" -> Color(0xFF89E051)
    "html" -> Color(0xFFE34C26)
    "css" -> Color(0xFF563D7C)
    "swift" -> Color(0xFFF05138)
    "dart" -> Color(0xFF00B4AB)
    "lua" -> Color(0xFF000080)
    "php" -> Color(0xFF4F5D95)
    "ruby" -> Color(0xFF701516)
    else -> Color(0xFF8B949E)
}

private fun fmtCount(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM".format(Locale.US, n / 1_000_000.0)
    n >= 1000 -> "%.1fk".format(Locale.US, n / 1000.0)
    else -> n.toString()
}

private fun fmtBytes(bytes: Long): String = Diagnostics.formatProgressBytes(bytes)

private fun fmtTime(at: Long): String {
    val now = Date()
    val then = Date(at)
    val thisYear = SimpleDateFormat("yyyy", Locale.getDefault()).format(now)
    val thatYear = SimpleDateFormat("yyyy", Locale.getDefault()).format(then)
    val pattern = if (thisYear == thatYear) "MM-dd HH:mm" else "yyyy-MM-dd"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(then)
}

private fun fmtSpeed(bytesPerSec: Long): String =
    if (bytesPerSec > 0) "${fmtBytes(bytesPerSec)}/s" else "—"

private fun fmtDuration(seconds: Long): String {
    if (seconds < 60) return "${seconds.coerceAtLeast(1)} 秒"
    val minutes = seconds / 60
    val secs = seconds % 60
    return if (minutes < 60) "${minutes} 分 ${secs} 秒" else "${minutes / 60} 时 ${minutes % 60} 分"
}

private fun capLabel(cap: String): String = when (cap) {
    "raw" -> "raw 原文件"
    "release" -> "release 发布资产"
    "clone" -> "clone git 克隆"
    "api" -> "api 接口"
    else -> cap
}
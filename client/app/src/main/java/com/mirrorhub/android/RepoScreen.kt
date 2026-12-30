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


// ---------- 仓库版本页 ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RepoScreen(repo: RepoView, state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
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
        } else if (repo.policyBlocked) {
            Box(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                LedgerEmpty(
                    RepoAccessPolicy.BLOCKED_MESSAGE,
                    "MirrorHub 当前只展示部分仓库，这个仓库不在开放范围内。你仍可在 GitHub 页面查看。",
                    "返回",
                ) { vm.closeRepo() }
            }
        } else {
            val shown = VersionFilter.apply(repo.versions, state.repoQuery, state.repoKind)
            val readmeOwner = repo.fullName.substringBefore('/')
            val readmeRepo = repo.fullName.substringAfter('/', "")
            val readmeBranch = repo.info?.defaultBranch?.takeIf { it.isNotBlank() } ?: "main"
            val readmeClipboard = LocalClipboardManager.current
            val readmeEnv = ReadmeRenderEnv(
                owner = readmeOwner,
                repo = readmeRepo,
                branch = readmeBranch,
                nodes = state.nodes,
                openLink = { raw ->
                    val resolved = MarkdownUrls.resolveLink(raw, readmeOwner, readmeRepo, readmeBranch)
                    when {
                        resolved == null -> vm.message("已拦截不安全的链接")
                        resolved.startsWith("#") -> vm.message("README 页内跳转暂不支持，可在浏览器打开查看")
                        else -> vm.openInBrowser(resolved)
                    }
                },
                openImage = { raw ->
                    val resolved = MarkdownUrls.resolveImage(raw, readmeOwner, readmeRepo, readmeBranch)
                    if (resolved == null) vm.message("图片地址不安全，已拦截") else vm.openInBrowser(resolved)
                },
                copy = { text ->
                    readmeClipboard.setText(AnnotatedString(text))
                    vm.message("已复制到剪贴板")
                },
            )
            val readmeDoc = remember(repo.readme) {
                repo.readme?.takeIf { it.isNotBlank() }?.let { Markdown.parse(it) }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item { RepoHeader(repo, state, vm) }
                repo.info?.let { info ->
                    item { RepoAppDetail(repo, info, state, vm::inspectApk) { apk -> vm.registerRepoApp(repo.fullName, apk) } }
                    item { Spacer(Modifier.height(6.dp)) }
                    item { RepoMetaBlock(repo, info, state, vm) }
                }
                repo.readme?.takeIf { it.isNotBlank() }?.let { readme ->
                    val doc = readmeDoc
                    if (doc != null && doc.blocks.isNotEmpty()) {
                        item(key = "readme-header") {
                            Spacer(Modifier.height(10.dp))
                            RepoReadmeHeader(readme, state, vm)
                        }
                        itemsIndexed(
                            items = doc.blocks,
                            key = { index, _ -> "readme-block-$index" },
                        ) { index, block ->
                            ReadmeBlockPanel(
                                block = block,
                                first = index == 0,
                                last = index == doc.blocks.lastIndex,
                                env = readmeEnv,
                            )
                        }
                        item { Spacer(Modifier.height(4.dp)) }
                    }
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
                                    "版本 ${repo.versions.size} 个 · 后面还有更多，可在底部继续加载"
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
                    if (repo.versionsTruncated) {
                        item {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (repo.loadMoreError != null) {
                                    Text(
                                        repo.loadMoreError,
                                        color = p.red,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                }
                                LedgerLink(
                                    when {
                                        repo.loadingMore -> "正在加载更多版本…"
                                        repo.loadMoreError != null -> "重试加载更多"
                                        else -> "加载更多版本"
                                    },
                                    enabled = !repo.loadingMore,
                                    onClick = vm::loadMoreVersions,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RepoHeader(repo: RepoView, state: UiState, vm: MainViewModel) {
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
internal fun RepoMetaBlock(repo: RepoView, info: GitHubApi.RepoInfo, state: UiState, vm: MainViewModel) {
    val favorited = state.favorites.any { it.key == "repo:${repo.fullName}" }
    val owner = repo.fullName.substringBefore('/')
    val key = starKey(repo.fullName)
    val starred = state.starStates[key]
    val starPending = state.starPending.contains(key)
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
            LedgerButton(
                text = when {
                    starPending -> "处理中…"
                    !state.tokenSaved -> "登录后星标"
                    starred == true -> "★ 已星标"
                    else -> "☆ 星标"
                },
                onClick = {
                    if (!state.tokenSaved) vm.openLogin() else vm.toggleStar(repo.fullName)
                },
                enabled = !starPending,
                height = 42.dp,
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LedgerLink("在浏览器打开 ↗", onClick = { vm.openInBrowser("https://github.com/${repo.fullName}") })
            info.homepage?.takeIf { it.isNotBlank() }?.let { home ->
                val url = if (home.startsWith("http://") || home.startsWith("https://")) home else "https://$home"
                LedgerLink("项目主页 ↗", onClick = { vm.openInBrowser(url) })
            }
        }
        LedgerLink(
            "查看 $owner 的其他仓库 ↗",
            onClick = { vm.openAuthor(owner) },
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
internal fun RepoMetaGrid(info: GitHubApi.RepoInfo) {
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
internal fun RowScope.MetaCell(label: String, value: String, valueColor: Color? = null) {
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
internal fun MetaVLine() {
    val p = LocalLedger.current
    Box(Modifier.width(1.dp).fillMaxHeight().background(p.line2))
}

@Composable
internal fun RepoFilters(repo: RepoView, state: UiState, vm: MainViewModel) {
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
internal fun VersionCard(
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
internal fun AssetRow(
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
internal fun ReleaseNotes(v: GitHubApi.VersionEntry, state: UiState, vm: MainViewModel) {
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
internal fun VersionBadge(v: GitHubApi.VersionEntry) {
    val p = LocalLedger.current
    when {
        v.prerelease -> SquareTag("预发布", p.amber, filled = true)
        v.fromRelease -> SquareTag("正式版", p.green)
        else -> SquareTag("tag", p.muted)
    }
}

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


// ---------- 作者仓库列表 ----------

@Composable
internal fun AuthorScreen(author: AuthorView, state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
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
internal fun AuthorContent(author: AuthorView, state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    if (author.loading) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = p.text)
                Text("正在拉用户/组织资料和仓库列表…", color = p.muted, fontSize = 11.sp)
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
                    "这个用户或组织没有公开仓库",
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
                if (author.truncated) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (author.loadMoreError != null) {
                                Text(
                                    author.loadMoreError,
                                    color = p.red,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                            LedgerLink(
                                when {
                                    author.loadingMore -> "正在加载更多仓库…"
                                    author.loadMoreError != null -> "重试加载更多"
                                    else -> "加载更多仓库"
                                },
                                enabled = !author.loadingMore,
                                onClick = vm::loadMoreAuthorRepos,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AuthorHeader(author: AuthorView, state: UiState, vm: MainViewModel) {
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "@$login",
                        color = p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (profile?.isOrganization == true) {
                        Spacer(Modifier.width(6.dp))
                        SquareTag("组织", p.blue)
                    }
                }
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
internal fun RepoRow(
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

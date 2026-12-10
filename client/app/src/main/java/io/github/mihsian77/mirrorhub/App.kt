package io.github.mihsian77.mirrorhub

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LightColors = lightColorScheme(primary = Color(0xFF2F6BFF))
private val DarkColors = darkColorScheme(primary = Color(0xFF8CB0FF))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MirrorHubApp(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.msgSeq) {
        val msg = state.error ?: state.lastMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
    }

    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        val repo = state.repoView
        val author = state.authorView
        when {
            repo != null -> RepoScreen(repo, state, vm, snackbar)
            author != null -> AuthorScreen(author, state, vm, snackbar)
            else -> Scaffold(
                topBar = { TopAppBar(title = { Text(tabTitle(state.tab)) }) },
                bottomBar = { AppNav(state.tab, vm::selectTab) },
                snackbarHost = { SnackbarHost(snackbar) },
            ) { padding ->
                val content = Modifier.fillMaxSize().padding(padding)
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

private fun tabTitle(tab: Int): String = when (tab) {
    TAB_HOME -> "加速下载"
    TAB_DOWNLOADS -> "文件管理"
    TAB_FAVORITES -> "收藏"
    else -> "节点"
}

@Composable
private fun AppNav(selected: Int, onSelect: (Int) -> Unit) {
    NavigationBar {
        NavItem(TAB_HOME, selected, onSelect, "加速", Icons.Default.Home)
        NavItem(TAB_DOWNLOADS, selected, onSelect, "文件", Icons.Default.List)
        NavItem(TAB_FAVORITES, selected, onSelect, "收藏", Icons.Default.Star)
        NavItem(TAB_NODES, selected, onSelect, "节点", Icons.Default.Settings)
    }
}

@Composable
private fun RowScope.NavItem(
    tab: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    NavigationBarItem(
        selected = selected == tab,
        onClick = { onSelect(tab) },
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label) },
    )
}

@Composable
private fun HomeScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primary,
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "MirrorHub",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                    "GitHub 加速下载，节点坏了自动换下一个",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
            }
        }
        OutlinedTextField(
            value = state.input,
            onValueChange = vm::onInputChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("GitHub 链接") },
            placeholder = { Text("https://github.com/owner/repo/releases/download/...") },
            supportingText = { Text("Release、raw、blob 地址直接下；仓库地址看它的版本列表") },
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = vm::download, enabled = !state.downloading && state.input.isNotBlank()) {
                Text(if (state.downloading) "下载中" else "下载")
            }
            Button(onClick = vm::probe, enabled = !state.probing) {
                Text(if (state.probing) "测速中" else "测速")
            }
        }
        if (state.downloading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text("已下载 ${fmtBytes(state.progressBytes)}", style = MaterialTheme.typography.bodySmall)
        }
        if (state.history.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("最近下载", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.selectTab(TAB_DOWNLOADS) }) { Text("查看全部") }
            }
            state.history.take(3).forEach { DownloadItem(it, vm) }
        }
    }
}

@Composable
private fun DownloadsScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val files = state.files
    if (files.isEmpty()) {
        EmptyHint("下载完成的文件会出现在这里，按类型分组，点一下就能用别的应用打开。", modifier)
        return
    }
    val grouped = files.groupBy { it.category }
    val filtered = state.fileFilter?.let { f -> grouped[f] ?: emptyList() } ?: files
    LazyColumn(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                "共 ${files.size} 个文件 · ${fmtBytes(files.sumOf { it.bytes })}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChipText("全部", state.fileFilter == null) { vm.setFileFilter(null) }
                FileCategory.ORDER.forEach { cat ->
                    val n = grouped[cat]?.size ?: 0
                    if (n > 0) FilterChipText("$cat $n", state.fileFilter == cat) { vm.setFileFilter(cat) }
                }
            }
        }
        items(filtered) { row ->
            FileCard(row, vm)
        }
    }
}

@Composable
private fun FilterChipText(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FileCard(row: FileRow, vm: MainViewModel) {
    Card {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                row.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${row.category} · ${fmtBytes(row.bytes)} · ${fmtTime(row.at)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.openFile(row.path) }) { Text("打开") }
                IconButton(onClick = { vm.shareFile(row.path) }) {
                    Icon(Icons.Default.Share, contentDescription = "分享")
                }
                IconButton(onClick = { vm.deleteFile(row.path) }) {
                    Icon(Icons.Default.Delete, contentDescription = "删除")
                }
            }
        }
    }
}

@Composable
private fun DownloadItem(row: HistoryRow, vm: MainViewModel, showActions: Boolean = true) {
    Card {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    row.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${fmtBytes(row.bytes)} · ${fmtTime(row.at)} · ${row.nodeId ?: "直连"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showActions) {
                TextButton(onClick = { vm.openFile(row.file) }) { Text("打开") }
                IconButton(onClick = { vm.shareFile(row.file) }) {
                    Icon(Icons.Default.Share, contentDescription = "分享")
                }
            }
        }
    }
}

@Composable
private fun FavoritesScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "收藏作者看他的仓库列表，收藏项目盯新 tag。点条目进详情看文件。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.favInput,
                onValueChange = vm::onFavInputChange,
                modifier = Modifier.weight(1f),
                label = { Text("作者或 owner/repo") },
                singleLine = true,
            )
            Button(onClick = vm::addFavorite) { Text("收藏") }
        }
        if (state.favorites.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("已收藏", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = vm::refreshFavorites, enabled = !state.favChecking) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Text(if (state.favChecking) "检查中" else "刷新")
                }
            }
            state.favorites.forEach { fav ->
                FavoriteItem(fav, vm)
            }
        } else {
            EmptyHint("还没有收藏。填个作者名试试，比如 mihsian77。", Modifier)
        }
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = state.tokenInput,
            onValueChange = vm::onTokenInputChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("GitHub token（可选）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.tokenSaved) "已存下，接口请求会带上" else "不填也能用，节点失败后直连只剩 60 次/小时",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = vm::saveToken) { Text(if (state.tokenSaved) "更新" else "保存") }
        }
        state.favMessage?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun FavoriteItem(fav: Favorite, vm: MainViewModel) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable {
            if (fav.isAuthor) vm.openAuthor(fav.name) else vm.openRepo(fav.name)
        },
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    fav.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (fav.isAuthor) "作者" else "项目",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = { vm.removeFavorite(fav.key) }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "取消收藏",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when {
                fav.updates.isNotEmpty() -> Text(
                    "有更新：" + fav.updates.joinToString("、"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                fav.error != null -> Text(
                    fav.error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                fav.checkedAt > 0 -> Text(
                    "没有新内容 · ${fmtTime(fav.checkedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NodesScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("节点", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::probe, enabled = !state.probing) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Text(if (state.probing) "测速中" else "测速")
            }
        }
        Text(
            "共 ${state.nodes.size} 个节点 · 可用 ${state.nodes.count { it.ok == true }} · 测完按延迟排",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.nodes.isEmpty()) {
            Text("没读到内置节点清单", style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.nodes) { NodeLine(it) }
        }
    }
}

@Composable
private fun NodeLine(row: NodeRow) {
    val dotColor = when (row.ok) {
        true -> MaterialTheme.colorScheme.primary
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("●", color = dotColor)
            Spacer(Modifier.width(8.dp))
            Text(
                row.id,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                row.latencyMs?.let { "${it}ms" } ?: "-",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            row.url.removePrefix("https://") + "  ·  " + row.capabilities.joinToString("/"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        row.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthorScreen(author: AuthorView, state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(author.name) },
                navigationIcon = {
                    IconButton(onClick = vm::closeAuthor) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        AuthorContent(author, vm, Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
private fun AuthorContent(author: AuthorView, vm: MainViewModel, modifier: Modifier) {
    when {
        author.loading -> Column(
            modifier = modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator()
            Text("正在拉仓库列表…", style = MaterialTheme.typography.bodySmall)
        }
        author.error != null -> Column(modifier = modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(author.error, color = MaterialTheme.colorScheme.error)
            Text(
                "接口请求先走 api 节点，全失败才直连。都不通的时候多半是网络或限流，填个 token 再试。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { vm.openAuthor(author.name) }) { Text("重试") }
        }
        else -> LazyColumn(
            modifier = modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "共 ${author.repos.size} 个仓库，按最近提交排序，点仓库看 Release 文件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(author.repos) { repo ->
                Card(modifier = Modifier.fillMaxWidth().clickable { vm.openRepo(repo.fullName) }) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                repo.fullName,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (repo.isFork) Text(
                                "fork",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        repo.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            "${repo.stars} stars · ${repo.pushedAt?.take(10) ?: "—"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepoScreen(repo: RepoView, state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(repo.fullName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = vm::closeRepo) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            repo.loading -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Text("正在拉版本列表…", style = MaterialTheme.typography.bodySmall)
            }
            repo.versions.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(repo.error ?: "这个项目还没有 Release 和 tag", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = vm::retryRepo) { Text("重试") }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                repo.info?.let { info ->
                    item { RepoInfoCard(info) }
                }
                item {
                    Text(
                        "版本 ${repo.versions.size} 个：Release 带文件，只有 tag 的下源码包",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(repo.versions) { v ->
                    VersionCard(v, state, vm)
                }
            }
        }
    }
}

@Composable
private fun RepoInfoCard(info: GitHubApi.RepoInfo) {
    Card {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            info.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                "★ ${info.stars} · 最近提交 ${info.pushedAt?.take(10) ?: "—"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VersionCard(v: GitHubApi.VersionEntry, state: UiState, vm: MainViewModel) {
    Card {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    v.tag,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                VersionBadge(v)
                v.publishedAt?.take(10)?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            v.notes?.let { notes ->
                Text(
                    notes.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            v.assets.forEach { asset ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            asset.name,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            fmtBytes(asset.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = { vm.downloadAsset(asset.downloadUrl, asset.name) },
                        enabled = !state.downloading,
                    ) { Text("下载") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { vm.downloadAsset(v.sourceZip, "${v.tag}.zip") },
                    enabled = !state.downloading,
                ) { Text("源码 zip") }
                OutlinedButton(
                    onClick = { vm.downloadAsset(v.sourceTar, "${v.tag}.tar.gz") },
                    enabled = !state.downloading,
                ) { Text("tar.gz") }
            }
        }
    }
}

@Composable
private fun VersionBadge(v: GitHubApi.VersionEntry) {
    val (label, color) = when {
        v.prerelease -> "预发布" to Color(0xFFB26A00)
        v.fromRelease -> "正式版" to Color(0xFF1B7F3B)
        else -> "tag" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.12f),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}

@Composable
private fun EmptyHint(text: String, modifier: Modifier) {
    Column(modifier = modifier.padding(24.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun fmtBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun fmtTime(at: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(at))

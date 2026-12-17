package io.github.mihsian77.mirrorhub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Shapes
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 和启动图标同一个底色，避免 App 内外两套蓝
private val Navy = Color(0xFF1A237E)

private val LightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF001158),
    secondary = Color(0xFF3F51B5),
    secondaryContainer = Color(0xFFE3E5FF),
    background = Color(0xFFF7F8FC),
    surface = Color.White,
    surfaceVariant = Color(0xFFEEF0F7),
    onSurfaceVariant = Color(0xFF5A5E6B),
    outlineVariant = Color(0xFFDBDEE9),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB3C0FF),
    onPrimary = Color(0xFF001158),
    primaryContainer = Color(0xFF2A3A80),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFFBCC5FF),
    background = Color(0xFF12131A),
    surface = Color(0xFF1B1C24),
    surfaceVariant = Color(0xFF242633),
    onSurfaceVariant = Color(0xFFC2C5D4),
    outlineVariant = Color(0xFF3A3D4D),
    error = Color(0xFFFFB4AB),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MirrorHubApp(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.msgSeq) {
        val msg = state.error ?: state.lastMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
    }

    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        shapes = AppShapes,
    ) {
        val repo = state.repoView
        val author = state.authorView
        when {
            repo != null -> RepoScreen(repo, state, vm, snackbar)
            author != null -> AuthorScreen(author, state, vm, snackbar)
            else -> Scaffold(
                topBar = { TopAppBar(title = { Text(tabTitle(state.tab)) }) },
                bottomBar = { AppNav(state.tab, vm::selectTab) },
                snackbarHost = { SnackbarHost(snackbar) },
                containerColor = MaterialTheme.colorScheme.background,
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

private fun tabTitle(tab: Int): String = when (tab) {
    TAB_HOME -> "加速下载"
    TAB_DOWNLOADS -> "文件管理"
    TAB_FAVORITES -> "收藏"
    else -> "节点"
}

@Composable
private fun AppNav(selected: Int, onSelect: (Int) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        NavItem(TAB_HOME, selected, onSelect, "加速", Icons.Default.Home)
        NavItem(TAB_DOWNLOADS, selected, onSelect, "文件", Icons.Default.List)
        NavItem(TAB_FAVORITES, selected, onSelect, "收藏", Icons.Default.Star)
        NavItem(TAB_NODES, selected, onSelect, "节点", Icons.Default.Build)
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

// ---------- 公用小件 ----------

@Composable
private fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier.fillMaxWidth()
    Card(
        modifier = if (onClick != null) base.clickable(onClick = onClick) else base,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

/** 用扩展名做色块标记，比通用文件图标好认，也不用额外图标依赖。 */
@Composable
private fun TypeBadge(text: String, color: Color, size: Dp = 38.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = if (text.length > 3) 9.sp else 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
        )
    }
}

private fun categoryColor(category: String): Color = when (category) {
    FileCategory.APK -> Color(0xFF2E7D32)
    FileCategory.ARCHIVE -> Color(0xFFB26A00)
    FileCategory.IMAGE -> Color(0xFF6A1B9A)
    FileCategory.DOC -> Color(0xFF1565C0)
    else -> Color(0xFF546E7A)
}

private fun extOf(name: String): String {
    val ext = name.substringAfterLast('.', "").uppercase(Locale.ROOT)
    return if (ext.isEmpty() || ext.length > 5) "FILE" else ext
}

@Composable
private fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun EmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.size(40.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun Chevron() {
    Icon(
        Icons.Default.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.outlineVariant,
    )
}

// ---------- 首页 ----------

@Composable
private fun HomeScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { BrandHeader() }
        item { LinkCard(state, vm) }
        if (state.downloading) item { ProgressCard(state, vm) }
        item {
            SectionHeader(
                "最近下载",
                if (state.history.isNotEmpty()) "查看全部" else null,
                if (state.history.isNotEmpty()) ({ vm.selectTab(TAB_DOWNLOADS) }) else null,
            )
        }
        if (state.history.isEmpty()) {
            item {
                EmptyState(
                    Icons.Default.Home,
                    "还没有下载记录",
                    "把 Release、raw 或 blob 链接贴到上面，节点坏了会自动换下一个",
                )
            }
        } else {
            items(state.history.take(3)) { DownloadItem(it, vm) }
        }
    }
}

@Composable
private fun BrandHeader() {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primary) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("MH", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "MirrorHub",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                    "GitHub 加速下载，节点坏了自动换下一个",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f),
                )
            }
        }
    }
}

@Composable
private fun LinkCard(state: UiState, vm: MainViewModel) {
    AppCard {
        Text("粘贴链接", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = state.input,
            onValueChange = vm::onInputChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Release / raw / 仓库 / 作者主页链接") },
            singleLine = true,
        )
        Text(
            "Release、raw、blob 地址直接下；仓库地址看版本列表，作者主页地址看它的仓库",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = vm::download,
                enabled = !state.downloading && state.input.isNotBlank(),
                modifier = Modifier.weight(1f),
            ) { Text(if (state.downloading) "下载中" else "下载") }
            OutlinedButton(
                onClick = vm::probe,
                enabled = !state.probing,
                modifier = Modifier.weight(1f),
            ) { Text(if (state.probing) "测速中" else "节点测速") }
        }
        Text(
            "节点测速是挨个请求节点池里的节点，挑出快的排前面；下载时优先用排行靠前的节点，跟上面这条链接无关",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProgressCard(state: UiState, vm: MainViewModel) {
    val total = state.totalBytes
    val fraction = if (total != null && total > 0) {
        (state.progressBytes.toFloat() / total).coerceIn(0f, 1f)
    } else null

    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    state.downloadName ?: "正在下载",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (total != null) {
                        "${fmtBytes(state.progressBytes)} / ${fmtBytes(total)}"
                    } else {
                        "已下载 ${fmtBytes(state.progressBytes)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                fraction?.let { "${(it * 100).toInt()}%" } ?: "…",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (fraction != null) {
            LinearProgressIndicator(
                progress = fraction,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.speedBytes > 0) "${fmtBytes(state.speedBytes)}/s" else "连接中…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { vm.cancelDownload() }) { Text("取消") }
        }
    }
}

@Composable
private fun DownloadItem(row: HistoryRow, vm: MainViewModel) {
    AppCard(onClick = { vm.openFile(row.file) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TypeBadge(extOf(row.title), categoryColor(FileCategory.of(row.title)))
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
            IconButton(onClick = { vm.shareFile(row.file) }) {
                Icon(Icons.Default.Share, contentDescription = "分享", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------- 文件管理 ----------

@Composable
private fun DownloadsScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val files = state.files
    if (files.isEmpty()) {
        Column(modifier = modifier) {
            EmptyState(
                Icons.Default.List,
                "还没有下载文件",
                "下载完的文件会出现在这里，按类型分组，点一下用别的应用打开",
                "去粘贴链接",
            ) { vm.selectTab(TAB_HOME) }
        }
        return
    }

    val grouped = files.groupBy { it.category }
    val filtered = state.fileFilter?.let { f -> grouped[f] ?: emptyList() } ?: files
    var pendingDelete by remember { mutableStateOf<FileRow?>(null) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "共 ${files.size} 个文件 · ${fmtBytes(files.sumOf { it.bytes })}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item { ExportDirCard(state, vm) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = state.fileFilter == null,
                        onClick = { vm.setFileFilter(null) },
                        label = { Text("全部", maxLines = 1, softWrap = false) },
                    )
                }
                items(FileCategory.ORDER.filter { (grouped[it]?.size ?: 0) > 0 }) { cat ->
                    FilterChip(
                        selected = state.fileFilter == cat,
                        onClick = { vm.setFileFilter(cat) },
                        label = {
                            Text("$cat ${grouped[cat]?.size ?: 0}", maxLines = 1, softWrap = false)
                        },
                    )
                }
            }
        }
        items(filtered) { row ->
            FileCard(row, state, vm, onDelete = { pendingDelete = row })
        }
        if (filtered.isEmpty()) {
            item {
                EmptyState(Icons.Default.List, "这个分类下没有文件", "换个分类看看，或者回首页下点新的")
            }
        }
    }

    pendingDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这个文件？") },
            text = { Text("${row.name}\n${fmtBytes(row.bytes)}，删了要重新下。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteFile(row.path)
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

/** 导出目录设置：选目录、自动导出开关、取消 */
@Composable
private fun ExportDirCard(state: UiState, vm: MainViewModel) {
    AppCard {
        Text("保存位置", style = MaterialTheme.typography.titleSmall)
        Text(
            state.exportDirName?.let { "下载完成后复制到「$it」" }
                ?: "只存在应用私有目录，卸载应用会一起删掉。选个目录可以复制一份到那里",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = vm::requestExportDir,
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) { Text("选择目录", style = MaterialTheme.typography.labelLarge) }
            if (state.exportDirName != null) {
                TextButton(onClick = { vm.setExportTree(null) }) { Text("取消", style = MaterialTheme.typography.labelLarge) }
            }
            Spacer(Modifier.weight(1f))
            if (state.exportDirName != null) {
                Text("自动复制", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(4.dp))
                Switch(
                    checked = state.exportAuto,
                    onCheckedChange = vm::setExportAuto,
                    modifier = Modifier.height(28.dp),
                )
            }
        }
    }
}

@Composable
private fun FileCard(row: FileRow, state: UiState, vm: MainViewModel, onDelete: () -> Unit) {
    var exportSheet by remember(row.path) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    AppCard(onClick = { vm.openFile(row.path) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TypeBadge(extOf(row.name), categoryColor(row.category))
            Text(
                row.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${row.category} · ${fmtBytes(row.bytes)} · ${fmtTime(row.at)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.shareFile(row.path) }, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = "分享",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            TextButton(
                onClick = { exportSheet = true },
                modifier = Modifier.height(32.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) { Text("导出", style = MaterialTheme.typography.labelMedium) }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (row.shownPath.isNotBlank()) {
            Text(
                "./" + row.shownPath,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable {
                    clipboard.setText(AnnotatedString(row.path))
                    vm.message("路径已复制")
                },
            )
        }
        if (exportSheet) {
            AlertDialog(
                onDismissRequest = { exportSheet = false },
                title = { Text("把 ${row.name} 存到别处") },
                text = {
                    Text(
                        if (state.exportDirName != null) {
                            "可以复制到已选的「${state.exportDirName}」，也可以临时挑个位置另存"
                        } else {
                            "还没选保存目录，可以用「另存为」自己挑一个位置"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        exportSheet = false
                        vm.requestSaveAs(row.path)
                    }) { Text("另存为…") }
                },
                dismissButton = {
                    Row {
                        if (state.exportDirName != null) {
                            TextButton(onClick = {
                                exportSheet = false
                                vm.exportFileToDir(row.path)
                            }) { Text("存到已选目录") }
                        }
                        TextButton(onClick = { exportSheet = false }) { Text("取消") }
                    }
                },
            )
        }
    }
}

// ---------- 收藏 ----------

@Composable
private fun FavoritesScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "收藏作者看他的仓库列表，收藏项目盯新 tag。点进去看文件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { AddFavoriteCard(state, vm) }
        item {
            SectionHeader(
                "已收藏",
                if (state.favorites.isNotEmpty()) (if (state.favChecking) "检查中" else "刷新") else null,
                if (state.favorites.isNotEmpty()) vm::refreshFavorites else null,
            )
        }
        if (state.favorites.isEmpty()) {
            item { EmptyState(Icons.Default.Star, "还没有收藏", "填个作者名试试，比如 mihsian77") }
        } else {
            items(state.favorites) { fav -> FavoriteItem(fav, vm) }
        }
        item { TokenCard(state, vm) }
    }
}

@Composable
private fun AddFavoriteCard(state: UiState, vm: MainViewModel) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = state.favInput,
                onValueChange = vm::onFavInputChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("作者或 owner/repo") },
                singleLine = true,
            )
            Button(onClick = vm::addFavorite) { Text("收藏") }
        }
        state.favMessage?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun FavoriteItem(fav: Favorite, vm: MainViewModel) {
    AppCard(onClick = { if (fav.isAuthor) vm.openAuthor(fav.name) else vm.openRepo(fav.name) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TypeBadge(if (fav.isAuthor) "@" else fav.name.substringAfter('/').take(1).uppercase(), Navy)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    fav.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (fav.isAuthor) "作者 · 有新仓库会标出来" else "项目 · 有新 tag 会标出来",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Chevron()
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (text, color) = when {
                fav.updates.isNotEmpty() ->
                    ("有更新：" + fav.updates.joinToString("、")) to MaterialTheme.colorScheme.primary
                fav.error != null -> fav.error.orEmpty() to MaterialTheme.colorScheme.error
                fav.checkedAt > 0 ->
                    ("没有新内容 · ${fmtTime(fav.checkedAt)}") to MaterialTheme.colorScheme.onSurfaceVariant
                else -> "还没检查过" to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = color,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = { vm.removeFavorite(fav.key) }) {
                Text(
                    "取消收藏",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TokenCard(state: UiState, vm: MainViewModel) {
    AppCard {
        Text("GitHub token（可选）", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = state.tokenInput,
            onValueChange = vm::onTokenInputChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("不填也能用，直连限 60 次/小时") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.tokenSaved) "已存下，接口请求会带上" else "填了之后额度高很多，也存在本机",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = vm::saveToken) { Text(if (state.tokenSaved) "更新" else "保存") }
        }
    }
}

// ---------- 节点 ----------

@Composable
private fun NodesScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val okRows = state.nodes.filter { it.ok == true }
    val failRows = state.nodes.filter { it.ok == false }
    val untested = state.nodes.filter { it.ok == null }
    val caps = state.nodes.flatMap { it.capabilities }.distinct().sorted()

    // 排行名次按完整列表算，筛选之后名次不跟着变
    val rankOf = HashMap<String, Int>()
    okRows.forEachIndexed { i, row -> rankOf[row.id] = i + 1 }

    val shown = state.nodes.filter { row ->
        val byState = when (state.nodeFilter) {
            "ok" -> row.ok == true
            "fail" -> row.ok == false
            "untested" -> row.ok == null
            else -> true
        }
        val byCap = state.nodeCap == null || state.nodeCap in row.capabilities
        val q = state.nodeQuery.trim()
        val byQuery = q.isEmpty() || row.id.contains(q, true) || row.url.contains(q, true)
        byState && byCap && byQuery
    }

    Column(modifier = modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.poolTotal > state.nodes.size) {
                        "共 ${state.nodes.size} 个节点，池内 ${state.poolTotal}"
                    } else {
                        "共 ${state.nodes.size} 个节点"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    when {
                        state.probing -> "测速中 ${state.probeDone}/${state.probeTotal}"
                        okRows.isEmpty() -> "还没测速"
                        else -> "可用 ${okRows.size}/${state.nodes.size} · 最快 ${okRows.first().latencyMs ?: 0}ms ${okRows.first().id}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                state.dataUpdatedAt?.let { at ->
                    Text(
                        if (state.dataStale) "数据 ${fmtTime(at)} · 已过期" else "数据 ${fmtTime(at)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.dataStale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OutlinedButton(
                onClick = vm::refreshPool,
                enabled = !state.refreshing,
                modifier = Modifier.height(40.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                if (state.refreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("刷新")
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { vm.probe() },
                enabled = !state.probing,
                modifier = Modifier.height(40.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                if (state.probing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (state.probing) "测速中" else "测速")
            }
        }
        if (state.probing) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (state.probeTotal == 0) 0f else state.probeDone.toFloat() / state.probeTotal },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = state.nodeQuery,
            onValueChange = vm::setNodeQuery,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("搜节点 id 或域名", style = MaterialTheme.typography.bodySmall) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall,
            shape = RoundedCornerShape(10.dp),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChipPill("全部 ${state.nodes.size}", state.nodeFilter == "all") { vm.setNodeFilter("all") }
            }
            item {
                FilterChipPill("可用 ${okRows.size}", state.nodeFilter == "ok") { vm.setNodeFilter("ok") }
            }
            item {
                FilterChipPill("失败 ${failRows.size}", state.nodeFilter == "fail") { vm.setNodeFilter("fail") }
            }
            item {
                FilterChipPill("未测 ${untested.size}", state.nodeFilter == "untested") { vm.setNodeFilter("untested") }
            }
            if (caps.size > 1) {
                item {
                    FilterChipPill("全部能力", state.nodeCap == null) { vm.setNodeCap(null) }
                }
                items(caps) { cap ->
                    FilterChipPill(cap, state.nodeCap == cap) { vm.setNodeCap(if (state.nodeCap == cap) null else cap) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (state.nodes.isEmpty()) {
            EmptyState(Icons.Default.Build, "没读到内置节点清单", "重新装一次，或者检查 assets/bootstrap.json 有没有打进去")
        } else if (shown.isEmpty()) {
            EmptyState(Icons.Default.Search, "没有匹配的节点", "换个关键词，或者清掉下面的筛选")
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(shown) { index, row ->
                    NodeItem(row, rankOf[row.id])
                    if (index < shown.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
        }
        if (failRows.isNotEmpty() && !state.probing) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "有 ${failRows.size} 个节点没通，换网络后可以只重测这部分",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.probe(failedOnly = true) }) { Text("重测失败") }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        shape = RoundedCornerShape(10.dp),
    )
}

@Composable
private fun LegendRow() {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(MaterialTheme.colorScheme.primary, "可用")
        LegendItem(MaterialTheme.colorScheme.error, "失败")
        LegendItem(MaterialTheme.colorScheme.outlineVariant, "未测")
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NodeItem(row: NodeRow, rank: Int? = null) {
    val dotColor = when (row.ok) {
        true -> MaterialTheme.colorScheme.primary
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.outlineVariant
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(dotColor))
            if (rank != null) {
                Text(
                    "#$rank",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(26.dp),
                )
            }
            Text(
                row.id,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LatencyPill(row.latencyMs, row.ok)
        }
        Text(
            row.url.removePrefix("https://") + " · " + row.capabilities.joinToString("/"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 18.dp),
        )
        row.error?.let {
            Row(
                modifier = Modifier.padding(start = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(13.dp))
                Text(
                    ProbeFailure.label(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun LatencyPill(latencyMs: Int?, ok: Boolean?) {
    // 没测过就写未测，不拿内置清单里的旧延迟冒充测速结果
    if (ok == null) {
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
            Text(
                "未测",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val (bg, fg) = when {
        ok == false -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f) to MaterialTheme.colorScheme.error
        latencyMs == null -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        latencyMs <= 150 -> Color(0xFF2E7D32).copy(alpha = 0.12f) to Color(0xFF2E7D32)
        latencyMs <= 400 -> Color(0xFFB26A00).copy(alpha = 0.12f) to Color(0xFFB26A00)
        else -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f) to MaterialTheme.colorScheme.error
    }
    Surface(shape = MaterialTheme.shapes.small, color = bg) {
        Text(
            if (ok == false) "失败" else latencyMs?.let { "${it}ms" } ?: "失败",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
        )
    }
}

// ---------- 作者仓库列表 ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthorScreen(author: AuthorView, state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(author.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = vm::closeAuthor) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        AuthorContent(author, state, vm, Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
private fun AuthorContent(author: AuthorView, state: UiState, vm: MainViewModel, modifier: Modifier) {
    when {
        author.loading -> Column(
            modifier = modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator()
            Text("正在拉仓库列表…", style = MaterialTheme.typography.bodySmall)
        }
        author.error != null -> Column(modifier = modifier) {
            EmptyState(
                Icons.Default.Warning,
                "没拉到仓库列表",
                "接口请求先走 api 节点，全失败才直连。多半是网络或限流，填个 token 再试。",
                "重试",
            ) { vm.openAuthor(author.name) }
            Text(
                author.error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
        author.repos.isEmpty() -> Column(modifier = modifier) {
            EmptyState(
                Icons.Default.Star,
                "这个作者没有公开仓库",
                "接口是通的，只是 ${author.name} 名下没有公开仓库或全部是私有仓库",
            )
        }
        else -> LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    buildString {
                        append("共 ${author.repos.size} 个仓库，按最近提交排序")
                        if (author.truncated) append("；只显示前 ${author.repos.size} 个")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                val origin = author.repos.count { !it.isFork }
                val forks = author.repos.count { it.isFork }
                val kinds = listOf(
                    "all" to "全部 ${author.repos.size}",
                    "origin" to "原创 $origin",
                    "fork" to "fork $forks",
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(kinds) { (kind, label) ->
                        FilterChip(
                            selected = state.authorKind == kind,
                            onClick = { vm.setAuthorKind(kind) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            items(
                when (state.authorKind) {
                    "origin" -> author.repos.filterNot { it.isFork }
                    "fork" -> author.repos.filter { it.isFork }
                    else -> author.repos
                }
            ) { repo ->
                RepoRow(repo) { vm.openRepo(repo.fullName) }
            }
        }
    }
}

@Composable
private fun RepoRow(repo: GitHubApi.RepoItem, onClick: () -> Unit) {
    val name = repo.fullName.substringAfter('/')
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TypeBadge(name.take(1).uppercase(), Navy)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (repo.isFork) RepoTag("fork")
                    if (repo.archived) RepoTag("归档")
                    if (repo.isPrivate) RepoTag("私有")
                    else RepoTag("公开")
                }
                repo.description?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (repo.topics.isNotEmpty()) {
                    Text(
                        repo.topics.take(4).joinToString("  ") { "#$it" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repo.language?.let { LangDot(it) }
                    Text(
                        buildString {
                            append("★ ${repo.stars}")
                            if (repo.forks > 0) append(" · fork ${repo.forks}")
                            append(" · 更新 ${repo.pushedAt?.take(10) ?: "—"}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Chevron()
        }
    }
}

/** 小标签：fork / 归档 / 私有 */
@Composable
private fun RepoTag(text: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 语言圆点 + 语言名，颜色按 GitHub 的主色近似取 */
@Composable
private fun LangDot(language: String) {
    val color = when (language.lowercase()) {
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Text(
            language,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

// ---------- 仓库版本页 ----------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
        containerColor = MaterialTheme.colorScheme.background,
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
            repo.versions.isEmpty() -> Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                EmptyState(
                    Icons.Default.Warning,
                    "没有版本可下",
                    repo.error ?: "这个项目还没发布过 Release，也没打过 tag",
                    "重试",
                ) { vm.retryRepo() }
            }
            else -> {
                val shown = VersionFilter.apply(repo.versions, state.repoQuery, state.repoKind)
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repo.info?.let { info ->
                        item {
                            RepoInfoCard(
                                info = info,
                                favorited = state.favorites.any { it.key == "repo:${repo.fullName}" },
                                onToggleFavorite = { vm.toggleRepoFavorite(repo.fullName) },
                                owner = repo.fullName.substringBefore('/'),
                                onOpenAuthor = { vm.openAuthor(repo.fullName.substringBefore('/')) },
                                onOpenBrowser = { vm.openInBrowser("https://github.com/${repo.fullName}") },
                            )
                        }
                    }
                    stickyHeader {
                        Surface(color = MaterialTheme.colorScheme.background) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                RepoFilters(state, vm)
                            }
                        }
                    }
                    item {
                        Text(
                            when {
                                shown.size != repo.versions.size ->
                                    "筛出 ${shown.size} / 共 ${repo.versions.size} 个版本"
                                repo.versionsTruncated ->
                                    "版本 ${repo.versions.size} 个 · 后面可能还有，完整列表去浏览器看"
                                else ->
                                    "版本 ${repo.versions.size} 个 · 点开展开资产，只有 tag 的版本只提供源码包"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (shown.isEmpty()) {
                        item {
                            Text(
                                "没有匹配的版本，换个版本号或者切回全部",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        itemsIndexed(shown) { index, v ->
                            VersionCard(v, state, vm, defaultExpanded = index == 0)
                        }
                    }
                }
            }
        }
    }
}

/** 版本表的搜索框和类型筛选，两个条件同时生效 */
@Composable
private fun RepoFilters(state: UiState, vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.repoQuery,
            onValueChange = vm::onRepoQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("搜版本号，比如 v0.1 或 data") },
            textStyle = MaterialTheme.typography.bodyMedium,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val kinds = listOf(
                VersionFilter.ALL to "全部",
                VersionFilter.RELEASE to "正式版",
                VersionFilter.PRERELEASE to "预发布",
                VersionFilter.TAG to "tag",
            )
            items(kinds) { (kind, label) ->
                FilterChip(
                    selected = state.repoKind == kind,
                    onClick = { vm.setRepoKind(kind) },
                    label = { Text(label) },
                )
            }
        }
    }
}

@Composable
private fun RepoInfoCard(
    info: GitHubApi.RepoInfo,
    favorited: Boolean,
    owner: String,
    onToggleFavorite: () -> Unit,
    onOpenAuthor: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    AppCard {
        info.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            "★ ${info.stars} · 最近提交 ${info.pushedAt?.take(10) ?: "—"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onToggleFavorite,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
            ) {
                Text(if (favorited) "已收藏" else "收藏", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onOpenBrowser,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
            ) {
                Text("浏览器打开", style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(
            "作者 $owner · 看他的其他仓库",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onOpenAuthor),
        )
    }
}

@Composable
private fun VersionCard(
    v: GitHubApi.VersionEntry,
    state: UiState,
    vm: MainViewModel,
    defaultExpanded: Boolean,
) {
    var expanded by remember(v.tag) { mutableStateOf(defaultExpanded) }
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        v.tag,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    VersionBadge(v)
                }
                Text(
                    buildString {
                        v.publishedAt?.take(10)?.let { append(it) }
                        if (v.assets.isNotEmpty()) {
                            if (isNotEmpty()) append(" · ")
                            append("${v.assets.size} 个文件")
                        }
                        if (isEmpty()) append(if (v.fromRelease) "没有挂文件" else "仅 tag，无发布时间")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "收起" else "展开",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            ReleaseNotes(v, vm)
            val sections = AssetGroup.group(v.assets)
            val showHeaders = sections.size > 1
            var folded by remember(v.tag) { mutableStateOf(setOf<String>()) }
            sections.forEach { section ->
                val isFolded = showHeaders && section.label in folded
                if (showHeaders) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                folded = if (isFolded) folded - section.label else folded + section.label
                            }
                            .padding(top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${section.label} · ${section.assets.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            if (isFolded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = if (isFolded) "展开${section.label}" else "收起${section.label}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (!isFolded) section.assets.forEach { asset ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    AssetRow(asset, enabled = !state.downloading) {
                        vm.downloadAsset(asset.downloadUrl, asset.name)
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "源码包",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { vm.downloadAsset(v.sourceZip, "${v.tag}.zip") },
                    enabled = !state.downloading,
                ) { Text(".zip") }
                TextButton(
                    onClick = { vm.downloadAsset(v.sourceTar, "${v.tag}.tar.gz") },
                    enabled = !state.downloading,
                ) { Text(".tar.gz") }
            }
        }
    }
}

/** 一个资产行：类型徽标 + 文件名 + 大小 + 下载 */
@Composable
private fun AssetRow(asset: GitHubApi.ReleaseAsset, enabled: Boolean, onDownload: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TypeBadge(extOf(asset.name), categoryColor(FileCategory.of(asset.name)), size = 34.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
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
        TextButton(onClick = onDownload, enabled = enabled) { Text("下载") }
    }
}

/** 更新日志：默认四行，长的给展开；markdown 不渲染，想看排版点浏览器 */
@Composable
private fun ReleaseNotes(v: GitHubApi.VersionEntry, vm: MainViewModel) {
    val notes = v.notes?.let { Notes.plain(it) }?.takeIf { it.isNotEmpty() } ?: return
    var open by remember(v.tag) { mutableStateOf(false) }
    val long = notes.length > 200 || notes.count { it == '\n' } >= 4
    Text(
        notes,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = if (open) Int.MAX_VALUE else 4,
        overflow = TextOverflow.Ellipsis,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (long) {
            TextButton(onClick = { open = !open }) {
                Text(if (open) "收起日志" else "展开日志")
            }
        }
        Spacer(Modifier.weight(1f))
        v.releaseUrl?.let { url ->
            TextButton(onClick = { vm.openInBrowser(url) }) { Text("浏览器打开") }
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
    Surface(shape = MaterialTheme.shapes.small, color = color.copy(alpha = 0.12f)) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}

private fun fmtBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun fmtTime(at: Long): String {
    val now = Date()
    val then = Date(at)
    val thisYear = SimpleDateFormat("yyyy", Locale.getDefault()).format(now)
    val thatYear = SimpleDateFormat("yyyy", Locale.getDefault()).format(then)
    val pattern = if (thisYear == thatYear) "MM-dd HH:mm" else "yyyy-MM-dd"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(then)
}

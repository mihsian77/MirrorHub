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


// ---------- 文件管理 ----------

@Composable
internal fun DownloadsScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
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
        item { LedgerScreenHeading("文件", 3, "LOCAL ARTIFACTS / 本地产物清单") }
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
                        LedgerLink("检查安装包信息", onClick = { exportRow = null; vm.inspectApk(row.path) })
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
internal fun QueueRow(task: DownloadTask, vm: MainViewModel, wifiWaiting: Boolean, showDivider: Boolean) {
    val p = LocalLedger.current
    val total = task.totalBytes
    val fraction = if (total != null && total > 0) (task.progressBytes.toFloat() / total).coerceIn(0f, 1f) else null
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    task.title.ifBlank { task.url.substringBefore('?').substringAfterLast('/').ifBlank { "未命名文件" } },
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
            if (task.kind == KIND_DIRECT) {
                Spacer(Modifier.height(2.dp))
                Text("HTTP(S) 直链 · 只连源站", color = p.muted, fontSize = 9.sp)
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
internal fun FailedRow(row: HistoryRow, vm: MainViewModel, showDivider: Boolean) {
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
internal fun ExportFailureRow(row: ExportFailure, vm: MainViewModel, showDivider: Boolean) {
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
internal fun ExportDirSection(state: UiState, vm: MainViewModel) {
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
internal fun WifiOnlySection(state: UiState, vm: MainViewModel) {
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
            "单节点或源站的多连接 Range 分块数，默认 4（直链最多 4）；只影响之后新开始或继续的下载，不支持 Range 时自动回退单流。",
            color = p.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
        Spacer(Modifier.height(8.dp))
        LedgerDivider()
    }
}

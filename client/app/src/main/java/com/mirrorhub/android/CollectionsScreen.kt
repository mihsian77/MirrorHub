package com.mirrorhub.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 本地合集子页：新建/重命名/删除、添加/移除仓库、JSON 导入导出。只读写本机。 */
@Composable
internal fun CollectionsScreen(state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    BackHandler { vm.closeCollections() }
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<LocalCollection?>(null) }
    var deleteTarget by remember { mutableStateOf<LocalCollection?>(null) }
    var addTarget by remember { mutableStateOf<LocalCollection?>(null) }
    var showImport by remember { mutableStateOf(false) }
    var exportJson by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            LedgerSubTopBar(
                backLabel = "首页",
                onBack = vm::closeCollections,
                actionLabel = "新建合集",
                onAction = { showCreate = true },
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
                    title = "本地合集",
                    number = 0,
                    subtitle = "COLLECTIONS / 本机保存 · 可导入导出",
                    numberLabel = "分册",
                )
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LedgerButton(
                        text = "新建合集",
                        onClick = { showCreate = true },
                        height = 42.dp,
                        modifier = Modifier.weight(1f),
                    )
                    LedgerOutlineButton(
                        text = "导入 JSON",
                        onClick = { showImport = true },
                        height = 42.dp,
                        modifier = Modifier.weight(1f),
                    )
                    LedgerOutlineButton(
                        text = "导出 JSON",
                        onClick = { exportJson = vm.collectionsJson() },
                        enabled = state.collections.isNotEmpty(),
                        height = 42.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item { Spacer(Modifier.height(6.dp)) }
            item {
                Text(
                    "合集只保存在本机，不会上传；导入 JSON 会整体替换本机合集。",
                    color = p.muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                )
            }
            item { Spacer(Modifier.height(6.dp)) }
            item {
                LedgerSectionLabel(
                    index = "01",
                    title = "我的合集",
                    caption = "${state.collections.size} 个",
                )
            }
            if (state.collections.isEmpty()) {
                item {
                    LedgerEmpty(
                        "还没有合集",
                        "按场景把常用仓库分组，比如「本地传输」「终端工具」。新建后可在首页快速打开。",
                    )
                }
            } else {
                itemsIndexed(state.collections, key = { _, item -> item.id }) { index, collection ->
                    CollectionCard(
                        collection = collection,
                        vm = vm,
                        onRename = { renameTarget = collection },
                        onDelete = { deleteTarget = collection },
                        onAddApp = { addTarget = collection },
                    )
                    if (index < state.collections.lastIndex) LedgerDivider()
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Text(
                    "导入格式：{\"schema\":1,\"collections\":[{\"id\":\"c1\",\"name\":\"本地传输\",\"apps\":[\"localsend/localsend\"]}]}",
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                    lineHeight = 14.sp,
                )
            }
        }
    }

    if (showCreate) {
        CollectionNameDialog(
            title = "新建合集",
            initial = "",
            confirmLabel = "创建",
            onDismiss = { showCreate = false },
            onConfirm = { name ->
                val error = vm.createCollection(name)
                if (error == null) showCreate = false
                error
            },
        )
    }

    renameTarget?.let { target ->
        CollectionNameDialog(
            title = "重命名合集",
            initial = target.name,
            confirmLabel = "保存",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                val error = vm.renameCollection(target.id, name)
                if (error == null) renameTarget = null
                error
            },
        )
    }

    addTarget?.let { target ->
        CollectionAddAppDialog(
            collectionName = target.name,
            onDismiss = { addTarget = null },
            onConfirm = { raw ->
                val error = vm.addAppToCollection(target.id, raw)
                if (error == null) addTarget = null
                error
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            shape = RectangleShape,
            containerColor = p.panel,
            title = { Text("删除合集？", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "「${target.name}」里有 ${target.apps.size} 个仓库。只删除本机合集记录，不会取消收藏、不会删除已下载文件，也不会影响 GitHub 仓库。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            },
            confirmButton = {
                LedgerLink("删除", color = p.red, onClick = {
                    vm.deleteCollection(target.id)
                    deleteTarget = null
                })
            },
            dismissButton = {
                LedgerLink("取消", color = p.muted, onClick = { deleteTarget = null })
            },
        )
    }

    if (showImport) {
        CollectionImportDialog(
            clipboard = clipboard,
            onDismiss = { showImport = false },
            onImport = { raw ->
                val error = vm.importCollections(raw)
                if (error == null) showImport = false
                error
            },
        )
    }

    exportJson?.let { json ->
        AlertDialog(
            onDismissRequest = { exportJson = null },
            shape = RectangleShape,
            containerColor = p.panel,
            title = { Text("导出 JSON", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${state.collections.size} 个合集 · 只包含合集名与 owner/repo，不含 token 或本机路径。",
                        color = p.muted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .border(1.dp, p.frame)
                            .background(p.bg2)
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                json,
                                color = p.text,
                                fontFamily = LedgerMono,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LedgerLink("复制", onClick = {
                        clipboard.setText(AnnotatedString(json))
                        vm.message("已复制合集 JSON")
                    })
                    LedgerLink("分享", onClick = { vm.shareText(json, "分享合集 JSON") })
                }
            },
            dismissButton = {
                LedgerLink("关闭", color = p.muted, onClick = { exportJson = null })
            },
        )
    }
}

@Composable
private fun CollectionCard(
    collection: LocalCollection,
    vm: MainViewModel,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onAddApp: () -> Unit,
) {
    val p = LocalLedger.current
    LedgerCard {
        Text(collection.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Black)
        Text("${collection.apps.size} 个仓库", color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp)
        if (collection.apps.isEmpty()) {
            Text(
                "还没有仓库，点下面「添加仓库」填 owner/repo 或仓库链接。",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        } else {
            collection.apps.forEachIndexed { index, repo ->
                if (index > 0) LedgerDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        repo,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { vm.openRepo(repo) }
                            .padding(vertical = 6.dp),
                        color = p.blue,
                        fontFamily = LedgerMono,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(4.dp))
                    LedgerLink("打开", onClick = { vm.openRepo(repo) })
                    LedgerLink("移除", color = p.muted, onClick = { vm.removeAppFromCollection(collection.id, repo) })
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LedgerLink("＋ 添加仓库", onClick = onAddApp)
            Spacer(Modifier.weight(1f))
            LedgerLink("重命名", color = p.muted, onClick = onRename)
            LedgerLink("删除", color = p.red, onClick = onDelete)
        }
    }
}

@Composable
private fun CollectionNameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> String?,
) {
    val p = LocalLedger.current
    var text by remember(initial) { mutableStateOf(initial) }
    var error by remember(initial) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RectangleShape,
        containerColor = p.panel,
        title = { Text(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LedgerTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "合集名称，最多 40 字",
                    maxLines = 1,
                )
                error?.let { Text(it, color = p.red, fontSize = 11.sp, lineHeight = 16.sp) }
            }
        },
        confirmButton = {
            LedgerLink(confirmLabel, onClick = {
                val err = onConfirm(text)
                if (err != null) error = err
            })
        },
        dismissButton = {
            LedgerLink("取消", color = p.muted, onClick = onDismiss)
        },
    )
}

@Composable
private fun CollectionAddAppDialog(
    collectionName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> String?,
) {
    val p = LocalLedger.current
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RectangleShape,
        containerColor = p.panel,
        title = { Text("添加到「$collectionName」", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LedgerTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "owner/repo 或 GitHub 仓库链接",
                    mono = true,
                )
                Text(
                    "只保存仓库名文本，不联网检查是否公开；打开仓库时仍按公开仓库规则加载。",
                    color = p.muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                )
                error?.let { Text(it, color = p.red, fontSize = 11.sp, lineHeight = 16.sp) }
            }
        },
        confirmButton = {
            LedgerLink("添加", onClick = {
                val err = onConfirm(text)
                if (err != null) error = err
            })
        },
        dismissButton = {
            LedgerLink("取消", color = p.muted, onClick = onDismiss)
        },
    )
}

@Composable
private fun CollectionImportDialog(
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    onDismiss: () -> Unit,
    onImport: (String) -> String?,
) {
    val p = LocalLedger.current
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RectangleShape,
        containerColor = p.panel,
        title = { Text("导入合集 JSON", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "导入会替换本机全部合集；只保存在本机，不会上传。",
                    color = p.muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                )
                LedgerTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "粘贴导出的 JSON",
                    mono = true,
                    singleLine = false,
                    maxLines = 8,
                    fontSize = 10,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LedgerLink("从剪贴板粘贴", onClick = {
                        text = clipboard.getText()?.text.orEmpty()
                        error = null
                    })
                    Spacer(Modifier.weight(1f))
                    if (text.isNotEmpty()) {
                        LedgerLink("清空", color = p.muted, onClick = { text = "" })
                    }
                }
                error?.let { Text(it, color = p.red, fontSize = 11.sp, lineHeight = 16.sp) }
            }
        },
        confirmButton = {
            LedgerLink("导入并替换", color = p.red, onClick = {
                val err = onImport(text)
                if (err != null) error = err
            })
        },
        dismissButton = {
            LedgerLink("取消", color = p.muted, onClick = onDismiss)
        },
    )
}
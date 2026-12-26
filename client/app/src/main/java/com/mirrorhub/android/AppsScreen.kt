package com.mirrorhub.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 已安装与更新中心：本地登记、检查更新、候选 APK 校验与跳过版本。 */
@Composable
internal fun AppsScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    var pendingRemove by remember { mutableStateOf<InstalledAppEntry?>(null) }
    val sorted = remember(state.apps, state.appUpdates) {
        state.apps.sortedWith(
            compareBy<InstalledAppEntry>(
                { state.appUpdates[it.packageName]?.hasUpdate != true },
                { it.label.lowercase() },
                { it.packageName },
            )
        )
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item { LedgerScreenHeading("应用", 2, "INSTALLED / 本地登记与更新") }
        item { Spacer(Modifier.height(10.dp)) }
        item { AppsSummaryCard(state, vm) }
        item { Spacer(Modifier.height(8.dp)) }
        item {
            LedgerSectionLabel(
                index = "02",
                title = "已登记应用",
                caption = "${state.apps.size} 个",
            )
        }
        if (sorted.isEmpty()) {
            item {
                LedgerEmpty(
                    "还没有登记应用",
                    "从文件页用系统安装器打开 APK 会自动登记；也可以扫描桌面应用，或在仓库页检查安装包后点「登记到应用管理」。",
                )
            }
        } else {
            itemsIndexed(sorted, key = { _, row -> row.packageName }) { index, entry ->
                InstalledAppRow(
                    entry = entry,
                    update = state.appUpdates[entry.packageName],
                    task = state.downloadQueue.firstOrNull { it.appUpdatePackage == entry.packageName },
                    vm = vm,
                    onRemove = { pendingRemove = entry },
                )
                if (index < sorted.lastIndex) LedgerDivider()
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { AppsPrivacyNote() }
    }

    pendingRemove?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            shape = RectangleShape,
            containerColor = p.panel,
            title = { Text("移除登记？", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${entry.label.ifBlank { entry.packageName }}（${entry.packageName}）\n只移除 MirrorHub 的本地登记与跳过版本记录，不会卸载应用，也不会删除已下载文件。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            },
            confirmButton = {
                LedgerLink("移除", color = p.red, onClick = {
                    vm.removeAppEntry(entry.packageName)
                    pendingRemove = null
                })
            },
            dismissButton = {
                LedgerLink("取消", color = p.muted, onClick = { pendingRemove = null })
            },
        )
    }
}

@Composable
private fun AppsSummaryCard(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val installed = state.apps.count { it.installed == true }
    val updateCount = state.appUpdates.values.count { it.hasUpdate }
    LedgerCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                installed.toString(),
                color = p.text,
                fontSize = 38.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 40.sp,
            )
            Text(
                " 个已安装",
                modifier = Modifier.padding(bottom = 4.dp),
                color = p.muted,
                fontSize = 11.sp,
            )
            Spacer(Modifier.weight(1f))
            if (updateCount > 0) {
                SquareTag("$updateCount 个可更新", p.blue)
            }
        }
        Text(
            buildString {
                append("上次检查 ")
                append(state.appsLastCheckedAt?.let { fmtTime(it) } ?: "未检查")
                append(" · 仅检查关联仓库的已安装应用")
            },
            color = p.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LedgerButton(
                text = if (state.appsChecking) "检查中…" else "检查更新",
                onClick = { vm.checkAppUpdates() },
                enabled = !state.appsChecking,
                height = 42.dp,
                modifier = Modifier.weight(1f),
            )
            LedgerOutlineButton(
                text = if (state.appsScanning) "扫描中…" else "扫描桌面应用",
                onClick = vm::scanInstalledApps,
                enabled = !state.appsScanning,
                height = 42.dp,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "候选更新会先校验包名、versionCode 递增、签名证书连续性、本机 ABI 与最低 API，通过后才拉起系统安装器；安装确认仍由系统弹窗完成。",
            color = p.muted,
            fontSize = 10.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun InstalledAppRow(
    entry: InstalledAppEntry,
    update: AppUpdateUi?,
    task: DownloadTask?,
    vm: MainViewModel,
    onRemove: () -> Unit,
) {
    val p = LocalLedger.current
    val label = entry.label.ifBlank { entry.packageName }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            AppGlyph(label, size = 46.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        color = p.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when (entry.installed) {
                        true -> SquareTag("已安装", p.green)
                        false -> SquareTag("未检测到", p.muted)
                        null -> SquareTag("待确认", p.amber)
                    }
                    if (update?.hasUpdate == true) {
                        Spacer(Modifier.width(4.dp))
                        SquareTag("可更新", p.blue)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    entry.packageName,
                    color = p.blue,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "v${entry.versionName.ifBlank { "—" }} · code ${if (entry.versionCode > 0) entry.versionCode else "—"}",
                    color = p.text,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    entry.repoFullName ?: "未关联 GitHub 仓库",
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (update?.checking == true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), color = p.text, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("正在检查更新…", color = p.muted, fontSize = 10.sp)
            }
        } else {
            val cand = update?.candidate
            if (cand != null) {
                Text(
                    "最新 ${cand.tag} · ${cand.assetName}",
                    color = p.text,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append(fmtBytes(cand.assetSize))
                        append(if (!cand.digest.isNullOrBlank()) " · 带 SHA-256 摘要" else " · 无发布摘要")
                        if (update.skipped) append(" · 已跳过")
                    },
                    color = p.muted,
                    fontSize = 9.sp,
                )
            }
            val status = update?.error ?: update?.message
            if (!status.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    status,
                    color = if (update?.error != null) p.red else if (update?.hasUpdate == true) p.green else p.muted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
            update?.error?.let {
                Spacer(Modifier.height(2.dp))
                LedgerLink("重试检查", onClick = { vm.checkAppUpdates() })
            }
        }

        if (task != null) {
            Spacer(Modifier.height(6.dp))
            val total = task.totalBytes
            val fraction = if (total != null && total > 0) (task.progressBytes.toFloat() / total).coerceIn(0f, 1f) else null
            LedgerProgress(fraction)
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        append(if (task.status == "paused") "更新包已暂停" else "更新包下载中")
                        if (total != null) append(" ${fmtBytes(task.progressBytes)} / ${fmtBytes(total)}")
                    },
                    modifier = Modifier.weight(1f),
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                )
                LedgerLink("去文件页", onClick = { vm.selectTab(TAB_DOWNLOADS) })
            }
        } else if (update?.verifiedPath != null) {
            Spacer(Modifier.height(6.dp))
            update.verifiedNote?.let {
                Text(it, color = p.green, fontSize = 10.sp, lineHeight = 14.sp)
            }
            LedgerLink("用系统安装器安装", onClick = { vm.installVerifiedApp(entry.packageName) })
        } else if (update?.hasUpdate == true) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LedgerButton(
                    text = "下载并更新",
                    onClick = { vm.downloadAppUpdate(entry.packageName) },
                    enabled = entry.installed == true,
                    height = 38.dp,
                )
                Spacer(Modifier.width(14.dp))
                LedgerLink("跳过此版本", color = p.muted, onClick = { vm.skipAppUpdate(entry.packageName) })
            }
        } else if (update?.skipped == true) {
            Spacer(Modifier.height(4.dp))
            LedgerLink("取消跳过", onClick = { vm.unskipAppUpdate(entry.packageName) })
        }

        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (entry.repoFullName == null) {
                Text(
                    "在仓库页检查安装包后可登记并关联仓库",
                    modifier = Modifier.weight(1f),
                    color = p.muted,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            LedgerLink("移除登记", color = p.red, onClick = onRemove)
        }
    }
}

@Composable
private fun AppsPrivacyNote() {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth()) {
        Text("隐私与边界", color = p.muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text(
            "只在本机保存登记应用的包名、名称、版本与签名证书；只有点「扫描桌面应用」才读取桌面可见的非系统应用，平时只核对已登记包名。清单不上传、不申请 QUERY_ALL_PACKAGES，不读取无关应用数据。检查更新走现有 GitHub API 设置，下载后仍需你在系统安装器中确认。",
            color = p.muted,
            fontSize = 9.sp,
            lineHeight = 14.sp,
        )
    }
}

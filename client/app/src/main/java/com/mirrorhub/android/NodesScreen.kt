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


// ---------- 节点 ----------

@Composable
internal fun NodesScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    var commandNode by remember { mutableStateOf<NodeRow?>(null) }
    val clipboard = LocalClipboardManager.current
    val scoreOf: (NodeRow) -> Long = { r -> probeScore(r.probeRank()) }
    val sorted = remember(state.nodes, state.nodeSort) {
        val by = when (state.nodeSort) {
            "snapshot" -> compareBy<NodeRow>(
                { it.sortTier() },
                { it.poolLatencyMs ?: Int.MAX_VALUE },
            )
            "local" -> compareBy<NodeRow>(
                { it.sortTier() },
                { it.latencyMs ?: Int.MAX_VALUE },
            )
            "speed" -> compareBy<NodeRow>(
                { it.sortTier() },
                { if ((it.speedBytesPerSec ?: 0L) > 0L) -it.speedBytesPerSec!! else Long.MAX_VALUE },
                { it.latencyMs ?: Int.MAX_VALUE },
            )
            else -> compareBy<NodeRow>(
                { it.sortTier() },
                { probeScore(it.probeRank()) },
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
    val bestNode = okRows.filter(commandReady).filter { it.isCleanPreferred() }.minByOrNull { scoreOf(it) }
        ?: okRows.filter(commandReady).minByOrNull { scoreOf(it) }
        ?: untested.filter(commandReady).filter { it.rangeOk != false }.minByOrNull { it.poolLatencyMs ?: Int.MAX_VALUE }
        ?: untested.filter(commandReady).minByOrNull { it.poolLatencyMs ?: Int.MAX_VALUE }
        ?: sorted.firstOrNull(commandReady)
    val caps = sorted.flatMap { it.capabilities }.distinct().sorted()
    val rankOf = HashMap<String, Int>()
    okRows.forEachIndexed { index, row -> rankOf[row.id] = index + 1 }
    // 「首选」只认本机实测综合分（延迟 + 512KB 传输），不跟着筛选或手动排序换人；
    // 吞吐异常或服务端分段失败的节点不参与首选，全都有问题时才退回延迟最优。
    val preferredId = remember(state.nodes) {
        val clean = state.nodes.filter { it.isCleanPreferred() }
        (clean.ifEmpty { state.nodes.filter { it.ok == true && it.latencyMs != null } })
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
                    "请重新安装应用恢复内置清单；仍不行可在设置页反馈",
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
internal fun StatusStrip(rows: List<NodeRow>) {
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
internal fun LegendItem(color: Color, label: String) {
    val p = LocalLedger.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).background(color))
        Text(label, color = p.muted, fontSize = 10.sp)
    }
}

@Composable
internal fun SortCell(label: String, selected: Boolean, onClick: () -> Unit) {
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
internal fun NodeRow(
    row: NodeRow,
    rank: Int?,
    preferred: Boolean,
    probing: Boolean,
    onProbe: () -> Unit,
    showDivider: Boolean,
) {
    val p = LocalLedger.current
    val failed = row.ok == false
    val score = if (row.ok == true) probeScore(row.probeRank()) else null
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
                    row.rangeOk == false -> {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            "服务端分段异常：${ProbeFailure.label(row.rangeError ?: "bad_content_range")}",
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
                        row.ok == null -> if (row.rangeOk == false) "分段异常" else "未测"
                        row.ok == false -> "失败"
                        row.speedBytesPerSec != null && row.speedBytesPerSec > 0 -> "512KB 样本"
                        row.speedError == "speed_bad_status" -> "仅单流"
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
                if (row.rangeOk != null && !(row.ok == null && row.rangeOk == false)) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        if (row.rangeOk) "分段 OK" else "分段异常",
                        color = if (row.rangeOk) p.green else p.red,
                        fontSize = 8.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            CapabilityMatrix(row.capabilities, Modifier.width(84.dp))
        }
        if (showDivider) LedgerDivider(Modifier.padding(horizontal = 16.dp))
    }
}

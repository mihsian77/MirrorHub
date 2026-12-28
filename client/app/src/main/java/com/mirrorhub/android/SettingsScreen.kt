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


@Composable
internal fun SettingsScreen(state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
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
                        Text("许可与第三方声明见下方", color = p.muted, fontSize = 10.sp)
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
                item { LedgerSectionLabel("02", "隐私口径") }
                item {
                    LedgerCard {
                        SettingsNote("不建账号、不做统计、不自动上传使用数据；设置与记录只存应用私有目录，系统备份已关闭。只有你主动提交反馈时，才会把表单内容、可选联系方式和节点地址、版本 / API / ABI 发给中继；反馈会创建为项目 Issue，公开仓库中正文与联系方式对所有人可见，请勿填写密码、token、身份证等敏感信息。")
                        SettingsNote("GitHub 原生登录（标准 OAuth 网页授权 + PKCE）只用于查看和操作你的公开星标；请求 public_repo 是星标接口要求的 scope（OAuth App 没有仅星标的细分权限，授权页可能显示为公开仓库完整权限），offline_access 用于换取可续期的 refresh token；应用只调用星标、用户资料与公开仓库读取接口，不会修改仓库内容。授权页由 Custom Tabs 或系统浏览器直连 github.com；授权码换 token 与续期经 HTTPS 发给中性中继 mirrorhub-feedback.netlify.app，Client Secret 只保存在中继服务端，中继不写请求日志、不保存 token；带 token 的 API 请求只直连 api.github.com。access / refresh token 与未完成的登录请求都由 Android Keystore 加密保存，不明文落盘，也不会发给加速节点。")
                        SettingsNote("测速与下载会连接镜像节点和 GitHub；只有你点「翻译」的那段文本（最多 2000 字符）会发给在线翻译服务（MyMemory / Google 翻译）。")
                        SettingsNote("系统分享进来的文本只在本地解析，不整段上传；诊断摘要也只在本机生成，不会自动发送。")
                        SettingsNote("仓库 README 通过 GitHub API 获取后在本地原生解析渲染，不加载 WebView，不执行其中的脚本；外部链接交给系统浏览器。")
                        SettingsNote("README 图片/徽章按图片地址从所在域名或加速节点加载，不携带 GitHub Token；远端图片会看到你的网络出口 IP。图片缓存在应用 cache 目录，可由系统清理。")
                        SettingsNote("文件页「检查安装包」只读取本地 APK 的 AndroidManifest 与签名证书，不联网、不上传；解析出的包名、版本、权限与签名摘要缓存在应用私有设置中。")
                        SettingsNote("应用页只在本机保存登记应用的包名、名称、版本与签名证书；只有点「扫描桌面应用」才读取桌面可见的非系统应用，平时只核对已登记包名。清单不上传、不申请 QUERY_ALL_PACKAGES，不读取无关应用数据。")
                        SettingsNote("应用更新从独立服务入口读取发布信息；Token 校验通过 GitHub API 获取。")
                        SettingsNote("私有仓库当前不展示、不收藏、不下载；仅 Wi-Fi 模式切到移动网络会暂停当前任务，连回 Wi-Fi 自动继续。")
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
                item { LedgerSectionLabel("03", "第三方组件与许可") }
                item {
                    LedgerCard {
                        SettingsNote("Kotlin、kotlinx.coroutines、kotlinx.serialization — Apache-2.0")
                        SettingsNote("AndroidX Core、Activity Compose、Lifecycle、Compose UI / Material3 — Apache-2.0")
                        SettingsNote("AndroidSVG — Apache-2.0")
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
internal fun SettingsNote(text: String) {
    val p = LocalLedger.current
    Text("· $text", color = p.text, fontSize = 11.sp, lineHeight = 17.sp)
}

@Composable
internal fun DataStatRow(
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
internal fun FileRowItem(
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

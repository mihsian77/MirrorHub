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


// ---------- 收藏 ----------

@Composable
internal fun FavoritesScreen(state: UiState, vm: MainViewModel, modifier: Modifier) {
    val p = LocalLedger.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item { LedgerScreenHeading("收藏", 4, "WATCHLIST / 收藏与关注") }
        item { Spacer(Modifier.height(6.dp)) }
        item { LedgerSectionLabel("01", "GitHub 账号") }
        item { GithubAccountCard(state, vm) }
        item { Spacer(Modifier.height(8.dp)) }
        if (state.tokenSaved) {
            item {
                LedgerSectionLabel(
                    index = "02",
                    title = "我的星标",
                    action = if (state.starredLoading) "同步中…" else "刷新",
                    onAction = if (state.starredLoading) null else vm::refreshStars,
                )
            }
            if (state.starredLoading && state.starred.isEmpty()) {
                item { LedgerEmpty("正在同步星标", "只读取公开仓库；不展示私有星标") }
            } else if (!state.starredLoaded) {
                item {
                    LedgerEmpty(
                        "尚未同步星标",
                        if (state.starredError != null) state.starredError else "点「刷新」拉取公开星标",
                    )
                }
            } else if (state.starred.isEmpty()) {
                item {
                    LedgerEmpty(
                        "还没有公开星标",
                        if (state.starredError != null) state.starredError else "进仓库页点「☆ 星标」后会同步到这里",
                    )
                }
            } else {
                items(state.starred) { repo ->
                    Column {
                        StarRow(repo, state, vm)
                        LedgerDivider()
                    }
                }
                if (state.starredError != null) {
                    item {
                        Text(state.starredError, modifier = Modifier.padding(vertical = 4.dp), color = p.red, fontSize = 10.sp)
                    }
                }
                if (state.starredTruncated) {
                    item {
                        Text(
                            "当前只加载了前 ${state.starred.size} 个公开星标，更多请到 GitHub 查看。",
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = p.muted,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        item { LedgerSectionLabel("03", "添加关注") }
        item {
            LedgerCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LedgerTextField(
                        value = state.favInput,
                        onValueChange = vm::onFavInputChange,
                        modifier = Modifier.weight(1f),
                        placeholder = "用户、组织或 owner/repo",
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
                index = "04",
                title = "已收藏",
                action = if (state.favorites.isNotEmpty()) (if (state.favChecking) "检查中…" else "刷新") else null,
                onAction = if (state.favorites.isNotEmpty()) vm::refreshFavorites else null,
            )
        }
        if (state.favorites.isEmpty()) {
            item { LedgerEmpty("还没有收藏", "填个用户名、组织名或 owner/repo 试试") }
        } else {
            itemsIndexed(state.favorites) { index, fav ->
                FavoriteRow(index, fav, vm)
                if (index < state.favorites.lastIndex) LedgerDivider()
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { LedgerSectionLabel(index = "05", title = "GitHub token（高级 / 手动）") }
        item { TokenSection(state, vm) }
    }
}

@Composable
private fun GithubAccountCard(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    LedgerCard {
        if (!state.tokenSaved) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GitHub 未登录", modifier = Modifier.weight(1f), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                SquareTag("未登录", p.muted)
            }
            Text(
                "原生 GitHub 登录用于同步和操作星标；不登录也能浏览、下载和收藏。使用 GitHub Device Flow，在浏览器输入应用显示的验证码完成授权，不经过自建中继；凭据由 Android Keystore 加密保存，带 token 的 API 请求只直连 api.github.com。",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            LedgerButton(
                text = "使用 GitHub 登录",
                onClick = vm::openLogin,
                modifier = Modifier.fillMaxWidth(),
                height = 42.dp,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        state.githubLogin?.let { "@$it" } ?: "已连接 GitHub",
                        color = p.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        (if (state.githubAuthMode == "oauth") "GitHub 原生登录" else "手动 token") +
                            " · 公开星标 ${state.starred.size} 个" + if (state.starredTruncated) "（已加载前 ${state.starred.size} 个）" else "",
                        color = p.muted,
                        fontSize = 11.sp,
                    )
                }
                SquareTag(if (state.githubAuthMode == "oauth") "已登录" else "token", p.green)
            }
            state.starredError?.let {
                Text(it, color = p.red, fontSize = 10.sp, lineHeight = 14.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                LedgerLink(
                    if (state.starredLoading) "同步中…" else "刷新星标",
                    enabled = !state.starredLoading,
                    onClick = vm::refreshStars,
                )
                Spacer(Modifier.weight(1f))
                LedgerLink("退出登录", color = p.red, onClick = vm::clearToken)
            }
        }
    }
}

@Composable
private fun StarRow(repo: GitHubApi.RepoItem, state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val pending = state.starPending.contains(starKey(repo.fullName))
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).clickable { vm.openRepo(repo.fullName) },
        ) {
            Text(
                repo.fullName,
                color = p.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                repo.description?.takeIf { it.isNotBlank() } ?: "GitHub 星标 · ${repo.stars} 星",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        LedgerLink(
            if (pending) "处理中…" else "取消星标",
            enabled = !pending,
            color = p.muted,
            onClick = { vm.toggleStar(repo.fullName) },
        )
    }
}

@Composable
internal fun TokenSection(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    LedgerCard {
        Text(
            "推荐使用上面的 GitHub 原生登录；这里保留手动 token，适合只需要提高 API 额度或无法使用原生登录时。",
            color = p.muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("状态", modifier = Modifier.weight(1f), color = p.muted, fontSize = 10.sp)
            SquareTag(
                if (state.tokenSaved) "已保存" else "未设置",
                if (state.tokenSaved) p.green else p.muted,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "作用：只提高公开仓库的 GitHub API 查询额度（不填约 60 次/小时，填了约 5000 次/小时），用于用户/组织仓库列表、仓库信息/Release/tag、收藏更新检查。不提高文件下载速度，也不支持查看或下载私有仓库。",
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
internal fun FeedbackTabContent(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    val isNode = state.feedbackKind == Feedback.KIND_NODE
    val relayReady = state.feedbackRelayUrls.isNotEmpty()
    val statusText = when {
        state.feedbackConfigLoading -> "正在读取提交通道配置…"
        relayReady -> "免登录提交通道已配置：不附带账号或设备标识"
        state.feedbackConfigLoaded -> "提交通道尚未配置；可先用下面的复制或系统分享"
        else -> "正在等待提交通道配置，也可以直接使用下面的兜底方式"
    }
    Column {
        LedgerSectionLabel("01", "反馈与节点提交")
        LedgerCard {
            SettingsNote("不用登录 GitHub。直接提交会经中继创建为项目 Issue；中继没配置或连不上时，内容还在，可以复制或调起系统分享。")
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
                placeholder = "联系方式（可选，会随 Issue 公开）",
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "反馈会创建为项目 Issue；公开仓库中标题、正文、节点地址和联系方式对所有人可见，请勿填写密码、token、身份证等敏感信息。",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
            Spacer(Modifier.height(4.dp))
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
            }
            state.feedbackError?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = p.red, fontSize = 10.sp, lineHeight = 14.sp)
            }
            if (state.feedbackSubmitted) {
                Spacer(Modifier.height(6.dp))
                Text("已提交，维护者会收到这条反馈。", color = p.green, fontSize = 11.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(2.dp))
                LedgerLink("再写一条", color = p.muted, onClick = vm::resetFeedbackForm)
            } else {
                Spacer(Modifier.height(6.dp))
                LedgerButton(
                    text = when {
                        state.feedbackConfigLoading -> "读取通道配置中…"
                        state.feedbackSending -> "提交中…"
                        isNode -> "提交新节点"
                        else -> "提交反馈"
                    },
                    onClick = vm::submitFeedback,
                    enabled = !state.feedbackSending && !state.feedbackConfigLoading,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "自动附带当前版本、Android API 和 ABI，用于定位问题；不读取通讯录、不采集设备标识，也不上传日志。",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
internal fun AppUpdateSection(state: UiState, vm: MainViewModel) {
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
                        update == null -> "启动静默检查 + 后台每 12 小时检查应用更新"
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
            }
            Text(
                if (digestReady) "更新包走同一套节点选路与下载队列，完成后实算 SHA-256 并对照发布摘要，再交给系统安装器确认。"
                else "发布方未提供 SHA-256 摘要，已停用应用内自动更新；请手动下载并核对摘要。",
                color = p.muted,
                fontSize = 9.sp,
                lineHeight = 13.sp,
            )
        }
    }
}

@Composable
internal fun FavoriteRow(index: Int, fav: Favorite, vm: MainViewModel) {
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
                SquareTag(if (fav.isAuthor) "用户/组织" else "项目", p.muted)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (fav.isAuthor) "用户/组织 · 新仓库另记" else "项目 · 新 tag 与 Release 分开标记",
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

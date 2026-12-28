package com.mirrorhub.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 原生 GitHub 登录页：GitHub Device Flow，在浏览器输入一次性验证码，不依赖自建中继。 */
@Composable
internal fun GithubLoginScreen(state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    BackHandler { vm.closeLogin() }
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    val waiting = state.loginWaiting && !state.loginAuthUrl.isNullOrBlank()

    Scaffold(
        topBar = {
            LedgerSubTopBar(
                backLabel = "返回",
                onBack = vm::closeLogin,
                actionLabel = if (waiting) "取消登录" else null,
                onAction = if (waiting) ({ vm.closeLogin() }) else null,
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
                    title = "GitHub 登录",
                    number = 0,
                    subtitle = "GITHUB DEVICE FLOW",
                    numberLabel = "账号",
                )
            }
            item { Spacer(Modifier.height(8.dp)) }

            item {
                LedgerCard {
                    when {
                        state.loginBusy -> {
                            Text("正在向 GitHub 申请验证码…", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "正在连接 github.com，请稍候。",
                                color = p.muted,
                                fontSize = 11.sp,
                                lineHeight = 17.sp,
                            )
                        }
                        waiting -> {
                            Text("等待 GitHub 授权", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "验证码已复制到剪贴板，并已尝试打开 GitHub 官方验证页。在浏览器里登录后粘贴验证码并确认授权；回到 MirrorHub 会自动完成登录，不用手动复制 token。浏览器没有自动打开时，点下面的按钮。",
                                color = p.muted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            if (!state.loginCode.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        state.loginCode,
                                        color = p.text,
                                        fontFamily = LedgerMono,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.weight(1f))
                                    LedgerLink(
                                        "复制验证码",
                                        onClick = {
                                            clipboard.setText(AnnotatedString(state.loginCode))
                                            vm.emit("已复制验证码")
                                        },
                                    )
                                }
                                Text(
                                    "在 ${GitHubOAuth.VERIFY_URL.removePrefix("https://")} 输入上面的验证码。",
                                    color = p.muted,
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            LedgerButton(
                                text = "打开 GitHub 验证页 ↗",
                                onClick = vm::openGithubAuthPage,
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp,
                            )
                            Spacer(Modifier.height(4.dp))
                            LedgerLink("换一个浏览器打开（如 Opera）", onClick = vm::openGithubAuthInChooser)
                            if (state.loginExpiresAt > 0L) {
                                Text(
                                    "本次验证码有效期至 ${fmtTime(state.loginExpiresAt)}，过期后重新获取。",
                                    color = p.muted,
                                    fontSize = 10.sp,
                                )
                            }
                            if (state.loginError != null) {
                                Text(state.loginError, color = p.red, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LedgerLink("重新获取验证码", onClick = vm::startGithubLogin)
                                Spacer(Modifier.weight(1f))
                                LedgerLink("取消登录", color = p.muted, onClick = vm::closeLogin)
                            }
                        }
                        state.tokenSaved -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        state.githubLogin?.let { "@$it" } ?: "已连接 GitHub",
                                        color = p.text,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        if (state.githubAuthMode == "oauth") "已通过 GitHub 设备码流程登录" else "当前使用手动保存的 token",
                                        color = p.muted,
                                        fontSize = 11.sp,
                                    )
                                }
                                SquareTag(if (state.githubAuthMode == "oauth") "已登录" else "token", p.green)
                            }
                            if (state.loginError != null) {
                                Text(state.loginError, color = p.red, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                            if (GitHubOAuth.isConfigured()) {
                                LedgerButton(
                                    text = "切换 GitHub 账号",
                                    onClick = vm::startGithubLogin,
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 44.dp,
                                )
                            }
                            LedgerLink("退出当前 GitHub 登录", color = p.red, onClick = vm::clearToken)
                        }
                        !GitHubOAuth.isConfigured() -> {
                            Text("当前构建尚未配置 GitHub OAuth Client ID", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "需要在 GitHub 注册 OAuth App 并开启 Device Flow，再把公开的 Client ID 填入应用配置（GitHubOAuth.CLIENT_ID）。Device Flow 不需要 Client Secret，也不依赖自建中继。",
                                color = p.muted,
                                fontSize = 11.sp,
                                lineHeight = 17.sp,
                            )
                            if (state.loginError != null) {
                                Text(state.loginError, color = p.red, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                        }
                        else -> {
                            Text("使用 GitHub 账号登录", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "点击后向 GitHub 申请一次性验证码并打开官方验证页（Custom Tabs，不可用时回退系统浏览器）；可直接复用浏览器里已登录的 GitHub 会话、通行密钥或 2FA。确认授权后回到 MirrorHub 自动完成登录，客户端不接触密码，也不需要 Client Secret。",
                                color = p.muted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            LedgerButton(
                                text = "使用 GitHub 登录",
                                onClick = vm::startGithubLogin,
                                modifier = Modifier.fillMaxWidth(),
                                height = 46.dp,
                            )
                            if (state.loginError != null) {
                                Text(state.loginError, color = p.red, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
            item {
                LedgerCard {
                    Text("授权范围与隐私", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "• 请求 public_repo + offline_access：public_repo 用于星标公开仓库（GitHub 没有更细的星标权限，授权页可能显示为公开仓库完整权限）；offline_access 让 GitHub 签发可续期的 refresh token，避免 8 小时后突然掉登录。应用只调用星标/取消星标、读取用户资料和公开仓库数据，不修改仓库内容，不请求私有仓库权限。\n" +
                            "• 登录走 GitHub Device Flow：应用直连 github.com 申请一次性设备码与验证码，验证页由 Custom Tabs 或系统浏览器打开；授权与 token 续期只连接 GitHub 官方接口，不经过任何自建中继或加速节点。应用内不保存 Client Secret。\n" +
                            "• 登录凭据（access / refresh token）由 Android Keystore 加密保存；access token 到期前自动续期，接口返回 401 时只强制续期并重试一次；带 token 的 GitHub API 请求只直连 api.github.com，不经过加速节点。设备码只保存在内存，关闭登录页或退出后丢弃。\n" +
                            "• 退出登录会清除本机凭据与星标缓存；不登录也能正常浏览和下载公开仓库。",
                        color = p.muted,
                        fontSize = 11.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}
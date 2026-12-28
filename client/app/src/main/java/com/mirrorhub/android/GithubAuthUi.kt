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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 原生 GitHub 登录页：标准 OAuth 网页授权 + PKCE，回调自动回到应用，不需要复制验证码。 */
@Composable
internal fun GithubLoginScreen(state: UiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    BackHandler { vm.closeLogin() }
    val p = LocalLedger.current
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
                    subtitle = "GITHUB OAUTH / WEB AUTHORIZATION",
                    numberLabel = "账号",
                )
            }
            item { Spacer(Modifier.height(8.dp)) }

            item {
                LedgerCard {
                    when {
                        state.loginBusy -> {
                            Text("正在完成 GitHub 登录…", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "已收到 GitHub 的一次性授权码，正在通过中继换取 token。请稍候。",
                                color = p.muted,
                                fontSize = 11.sp,
                                lineHeight = 17.sp,
                            )
                        }
                        waiting -> {
                            Text("等待 GitHub 授权", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "已打开 GitHub 官方授权页，会复用浏览器里已登录的 GitHub 会话；登录并点击授权后自动回到 MirrorHub，不用复制验证码。",
                                color = p.muted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            LedgerButton(
                                text = "打开 GitHub 授权页 ↗",
                                onClick = vm::openGithubAuthPage,
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp,
                            )
                            Spacer(Modifier.height(4.dp))
                            LedgerLink("换一个浏览器授权（如 Opera）", onClick = vm::openGithubAuthInChooser)
                            if (state.loginExpiresAt > 0L) {
                                Text(
                                    "本次授权请求有效期至 ${fmtTime(state.loginExpiresAt)}，过期后重新发起。",
                                    color = p.muted,
                                    fontSize = 10.sp,
                                )
                            }
                            if (state.loginError != null) {
                                Text(state.loginError, color = p.red, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LedgerLink("重新发起授权", onClick = vm::startGithubLogin)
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
                                        if (state.githubAuthMode == "oauth") "已通过 GitHub 网页授权登录" else "当前使用手动保存的 token",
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
                                "需要在 GitHub 注册一个 OAuth App，把回调地址设为 ${GitHubOAuth.CALLBACK_URI}，再把公开的 Client ID 填入应用配置。Client Secret 只放中继服务端，不进入应用。",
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
                                "点击后通过 Custom Tabs（不可用时回退系统浏览器）打开 GitHub 官方授权页；浏览器里已登录的 GitHub 会话、通行密钥或 2FA 都可直接使用。确认后自动回到 MirrorHub，不需要输入或复制验证码，客户端也不接触密码。",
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
                            "• 授权页由 Custom Tabs 或系统浏览器直连 github.com；授权完成后 GitHub 通过 ${GitHubOAuth.CALLBACK_URI} 把一次性授权码交给应用。应用带 PKCE verifier 把授权码发给中性中继 ${GitHubOAuth.EXCHANGE_URL} 换取 token，Client Secret 只保存在中继服务端；中继不写请求日志、不保存 token。\n" +
                            "• 登录凭据（access / refresh token）由 Android Keystore 加密保存；access token 到期前自动续期，接口返回 401 时只强制续期并重试一次；带 token 的 GitHub API 请求只直连 api.github.com，不经过加速节点。\n" +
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

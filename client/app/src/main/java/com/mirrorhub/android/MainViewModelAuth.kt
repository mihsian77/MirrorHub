package com.mirrorhub.android

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val KEY_GITHUB_LOGIN = "github_login"
internal const val KEY_GITHUB_AUTH = "github_auth"
private const val TOKEN_REFRESH_WINDOW_MS = 5 * 60 * 1000L

/** 打开原生 GitHub 登录页（Device Flow）。 */
fun MainViewModel.openLogin() {
    _state.update { it.copy(loginOpen = true, loginError = null) }
}

/** 关闭登录页并停止未完成的设备码轮询。 */
fun MainViewModel.closeLogin() {
    loginJob?.cancel()
    loginJob = null
    pendingDeviceCode = null
    _state.update {
        it.copy(
            loginOpen = false,
            loginBusy = false,
            loginWaiting = false,
            loginAuthUrl = null,
            loginCode = null,
            loginExpiresAt = 0L,
            loginError = null,
        )
    }
}

/** 重新打开 GitHub 验证页；验证码过期或不存在时重新申请。 */
fun MainViewModel.openGithubAuthPage() {
    val url = _state.value.loginAuthUrl
    val expiresAt = _state.value.loginExpiresAt
    if (_state.value.loginWaiting && url == GitHubOAuth.VERIFY_URL &&
        expiresAt > System.currentTimeMillis()
    ) {
        _state.value.loginCode?.let { copyGithubCode(it) }
        openGithubAuthTab(url)
    } else {
        startGithubLogin()
    }
}

/** 让用户从系统浏览器选择器里指定浏览器（例如复用 Opera 里已有的 GitHub 登录态）。 */
fun MainViewModel.openGithubAuthInChooser() {
    val url = _state.value.loginAuthUrl
    val expiresAt = _state.value.loginExpiresAt
    if (!_state.value.loginWaiting || url != GitHubOAuth.VERIFY_URL ||
        expiresAt <= System.currentTimeMillis()
    ) {
        startGithubLogin()
        return
    }
    _state.value.loginCode?.let { copyGithubCode(it) }
    try {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val chooser = Intent.createChooser(view, "选择浏览器登录 GitHub")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        getApplication<Application>().startActivity(chooser)
    } catch (e: Exception) {
        emit("没有能打开这个链接的浏览器", true)
    }
}

/**
 * 优先用 Custom Tabs 打开 GitHub 验证页（可复用默认浏览器登录态）；
 * 设备没有可用 Custom Tabs 时回退到普通系统浏览器 Intent。
 */
private fun MainViewModel.openGithubAuthTab(url: String) {
    val app = getApplication<Application>()
    try {
        val intent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setUrlBarHidingEnabled(false)
            .build()
        intent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.launchUrl(app, Uri.parse(url))
    } catch (e: Exception) {
        openInBrowser(url)
    }
}

private fun MainViewModel.copyGithubCode(code: String) {
    runCatching {
        val cm = getApplication<Application>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("GitHub 验证码", code))
    }
}

/**
 * 发起 GitHub Device Flow：向 github.com 申请设备码，把用户验证码复制到剪贴板并打开官方验证页，
 * 同时在后台轮询换取 token；全程不需要 Client Secret，也不依赖自建中继。
 */
fun MainViewModel.startGithubLogin() {
    if (_state.value.loginBusy) return
    if (!GitHubOAuth.isConfigured()) {
        _state.update {
            it.copy(
                loginOpen = true,
                loginBusy = false,
                loginWaiting = false,
                loginAuthUrl = null,
                loginCode = null,
                loginExpiresAt = 0L,
                loginError = "当前构建尚未配置 GitHub OAuth Client ID，无法发起 GitHub 登录。",
            )
        }
        return
    }
    loginJob?.cancel()
    loginJob = null
    pendingDeviceCode = null
    _state.update {
        it.copy(
            loginOpen = true,
            loginBusy = true,
            loginWaiting = false,
            loginAuthUrl = null,
            loginCode = null,
            loginExpiresAt = 0L,
            loginError = null,
        )
    }
    loginJob = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { GitHubApi.requestDeviceCode() }
        when (result) {
            is GitHubOAuth.DeviceCodeResult.Failure -> stopGithubLogin(result.message)
            is GitHubOAuth.DeviceCodeResult.Success -> {
                val device = result.code
                pendingDeviceCode = device.deviceCode
                val expiresAt = System.currentTimeMillis() + device.expiresInSeconds * 1000L
                _state.update { s ->
                    if (!s.loginOpen) s else s.copy(
                        loginBusy = false,
                        loginWaiting = true,
                        loginAuthUrl = device.verificationUri,
                        loginCode = device.userCode,
                        loginExpiresAt = expiresAt,
                        loginError = null,
                    )
                }
                if (!_state.value.loginOpen) {
                    pendingDeviceCode = null
                    return@launch
                }
                copyGithubCode(device.userCode)
                openGithubAuthTab(device.verificationUri)
                pollDeviceToken(device)
            }
        }
    }
}

private suspend fun MainViewModel.pollDeviceToken(device: GitHubOAuth.DeviceCode) {
    var intervalMs = device.intervalSeconds * 1000L
    val deadline = System.currentTimeMillis() + device.expiresInSeconds * 1000L
    var lastTransientError: String? = null
    while (currentCoroutineContext().isActive) {
        val remaining = deadline - System.currentTimeMillis()
        if (remaining <= 0L) {
            stopGithubLogin("GitHub 授权已过期，请重新获取验证码")
            return
        }
        delay(minOf(intervalMs, remaining).coerceAtLeast(1_000L))
        if (System.currentTimeMillis() >= deadline) {
            stopGithubLogin("GitHub 授权已过期，请重新获取验证码")
            return
        }
        val result = withContext(Dispatchers.IO) { GitHubApi.pollDeviceToken(device.deviceCode) }
        when (result) {
            is GitHubOAuth.DeviceTokenResult.Success -> {
                if (pendingDeviceCode != device.deviceCode || !_state.value.loginOpen) return
                pendingDeviceCode = null
                completeGithubLogin(result.credentials)
                return
            }
            is GitHubOAuth.DeviceTokenResult.Pending -> {
                if (result.slowDown) intervalMs = (intervalMs + 5_000L).coerceAtMost(60_000L)
                if (lastTransientError != null) {
                    lastTransientError = null
                    _state.update { s -> if (!s.loginWaiting) s else s.copy(loginError = null) }
                }
            }
            is GitHubOAuth.DeviceTokenResult.Failure -> {
                if (result.permanent) {
                    stopGithubLogin(result.message)
                    return
                }
                intervalMs = (intervalMs + 2_000L).coerceAtMost(60_000L)
                if (lastTransientError != result.message) {
                    lastTransientError = result.message
                    _state.update { s ->
                        if (!s.loginWaiting) s else s.copy(loginError = "${result.message}，正在重试…")
                    }
                }
            }
        }
    }
}

private fun MainViewModel.stopGithubLogin(message: String) {
    pendingDeviceCode = null
    _state.update { s ->
        if (!s.loginOpen) s else s.copy(
            loginBusy = false,
            loginWaiting = false,
            loginAuthUrl = null,
            loginCode = null,
            loginExpiresAt = 0L,
            loginError = message,
        )
    }
}

private suspend fun MainViewModel.completeGithubLogin(credentials: GitHubOAuth.TokenCredentials) {
    val app = getApplication<Application>()
    val saved = synchronized(tokenLock) {
        if (!TokenStore.saveOAuth(
                app,
                credentials.accessToken,
                credentials.refreshToken,
                credentials.expiresIn,
                credentials.refreshTokenExpiresIn,
            )
        ) {
            false
        } else {
            authEpoch += 1
            cachedToken = credentials.accessToken
            tokenLoaded = true
            true
        }
    }
    if (!saved) {
        _state.update {
            it.copy(
                loginBusy = false,
                loginWaiting = false,
                loginError = "登录成功但系统密钥库不可用，凭据没有保存",
            )
        }
        return
    }
    // 先落地登录态，后续 /user 校验失败或被用户取消也不会留下“已保存 token 但界面未登录”的半状态。
    prefs().edit()
        .putString(KEY_GITHUB_AUTH, "oauth")
        .remove(KEY_GITHUB_LOGIN)
        .apply()
    _state.update { s ->
        s.copy(
            tokenSaved = true,
            tokenInput = "",
            tokenCheck = null,
            githubAuthMode = "oauth",
            githubLogin = null,
            loginOpen = false,
            loginBusy = false,
            loginWaiting = false,
            loginAuthUrl = null,
            loginCode = null,
            loginExpiresAt = 0L,
            loginError = null,
            starred = emptyList(),
            starredLoaded = false,
            starredLoading = false,
            starredTruncated = false,
            starredError = null,
            starStates = emptyMap(),
            starPending = emptySet(),
        )
    }
    emit("已登录 GitHub")
    refreshStars()
    _state.value.repoView?.fullName?.let { refreshStarStatus(it) }
    val check = withContext(Dispatchers.IO) { GitHubApi.checkToken(credentials.accessToken) }
    val login = check.login
    if (!login.isNullOrBlank()) {
        prefs().edit().putString(KEY_GITHUB_LOGIN, login).apply()
    }
    _state.update { s ->
        if (s.githubAuthMode != "oauth") s else s.copy(tokenCheck = check, githubLogin = login)
    }
    if (check.ok && !login.isNullOrBlank()) emit("已登录 GitHub：@$login")
}

/**
 * 登录续期：OAuth access token 临近过期或已过期时用 refresh token 换新的一对 token；
 * 接口返回 401 时传 forceRefresh=true 强制续期一次。刷新结果只在同一登录代次内落地。
 */
internal suspend fun MainViewModel.ensureValidGithubToken(
    notify: Boolean = false,
    forceRefresh: Boolean = false,
): String? {
    val current = token()
    if (current.isNullOrBlank()) return null
    if (_state.value.githubAuthMode != "oauth") return current
    val epoch = authEpoch
    return tokenRefreshMutex.withLock {
        if (epoch != authEpoch) return@withLock null
        val app = getApplication<Application>()
        val currentNow = token()
        if (currentNow.isNullOrBlank()) return@withLock null
        val now = System.currentTimeMillis()
        val expiresAt = TokenStore.accessExpiresAt(app)
        val accessExpired = expiresAt > 0L && expiresAt <= now
        val nearExpiry = expiresAt > 0L && expiresAt - now <= TOKEN_REFRESH_WINDOW_MS
        if (!forceRefresh && !nearExpiry && !accessExpired) return@withLock currentNow
        // 不带过期时间的旧 OAuth token 只允许在 401 时显式强制刷新，不做定时续期。
        if (!forceRefresh && expiresAt <= 0L) return@withLock currentNow
        val refresh = TokenStore.refreshToken(app)
        if (refresh.isNullOrBlank()) {
            if (forceRefresh || accessExpired) {
                clearExpiredGithubSession("GitHub 登录已过期，请重新登录")
                return@withLock null
            }
            return@withLock currentNow
        }
        val refreshExpires = TokenStore.refreshExpiresAt(app)
        if (refreshExpires > 0L && refreshExpires <= now) {
            if (forceRefresh || accessExpired) {
                clearExpiredGithubSession("GitHub 登录已过期，请重新登录")
                return@withLock null
            }
            return@withLock currentNow
        }
        val result = withContext(Dispatchers.IO) { GitHubApi.refreshOAuthToken(refresh) }
        if (epoch != authEpoch) return@withLock null
        when (result) {
            is GitHubOAuth.TokenResult.Success -> {
                val c = result.credentials
                val saved = synchronized(tokenLock) {
                    if (epoch != authEpoch) {
                        false
                    } else if (!TokenStore.saveOAuth(
                            app,
                            c.accessToken,
                            c.refreshToken ?: refresh,
                            c.expiresIn,
                            c.refreshTokenExpiresIn,
                        )
                    ) {
                        false
                    } else {
                        cachedToken = c.accessToken
                        tokenLoaded = true
                        true
                    }
                }
                if (!saved) {
                    if (epoch == authEpoch && notify) emit("GitHub 登录续期后凭据保存失败", true)
                    return@withLock null
                }
                c.accessToken
            }
            is GitHubOAuth.TokenResult.Failure -> {
                if (epoch != authEpoch) return@withLock null
                if (result.permanent) {
                    clearExpiredGithubSession(result.message)
                    null
                } else {
                    if (notify) emit("GitHub 登录续期失败：${result.message}", true)
                    if (forceRefresh || accessExpired) null else currentNow
                }
            }
        }
    }
}

/** 应用回到前台或启动时静默检查一次，避免 8 小时 token 过期后接口突然失败。 */
fun MainViewModel.maybeRefreshGithubToken() {
    if (_state.value.githubAuthMode != "oauth") return
    val app = getApplication<Application>()
    val expiresAt = TokenStore.accessExpiresAt(app)
    if (expiresAt <= 0L || expiresAt - System.currentTimeMillis() > TOKEN_REFRESH_WINDOW_MS) return
    if (tokenRefreshJob?.isActive == true) return
    tokenRefreshJob = viewModelScope.launch { ensureValidGithubToken(notify = false) }
}

internal fun MainViewModel.clearExpiredGithubSession(message: String) {
    val app = getApplication<Application>()
    synchronized(tokenLock) {
        authEpoch += 1
        TokenStore.clear(app)
        cachedToken = null
        tokenLoaded = true
    }
    prefs().edit().remove(KEY_GITHUB_LOGIN).remove(KEY_GITHUB_AUTH).apply()
    _state.update {
        it.copy(
            tokenSaved = false,
            tokenInput = "",
            tokenCheck = null,
            githubAuthMode = "none",
            githubLogin = null,
            loginBusy = false,
            loginWaiting = false,
            loginAuthUrl = null,
            loginCode = null,
            loginExpiresAt = 0L,
            loginError = if (it.loginOpen) message else null,
            starred = emptyList(),
            starredLoaded = false,
            starredLoading = false,
            starredTruncated = false,
            starredError = null,
            starStates = emptyMap(),
            starPending = emptySet(),
        )
    }
    emit(message, true)
}

/** 同步当前用户的公开星标；只保留公开仓库，私有仓库即使 token 可见也不展示。 */
fun MainViewModel.refreshStars() {
    if (token().isNullOrBlank()) {
        _state.update {
            it.copy(starred = emptyList(), starredLoaded = false, starredLoading = false, starredTruncated = false, starredError = null)
        }
        return
    }
    if (_state.value.starredLoading) return
    val epoch = authEpoch
    _state.update { it.copy(starredLoading = true, starredError = null) }
    viewModelScope.launch {
        var t = ensureValidGithubToken(notify = true)
        if (t.isNullOrBlank()) {
            if (epoch == authEpoch) {
                _state.update {
                    it.copy(
                        starredLoading = false,
                        starredError = if (token().isNullOrBlank()) null else "星标同步失败：登录续期失败，请检查网络后重试",
                    )
                }
            }
            return@launch
        }
        val firstToken = t
        var result = withContext(Dispatchers.IO) { GitHubApi.starredReposResult(firstToken) }
        if (result.unauthorized && epoch == authEpoch) {
            t = ensureValidGithubToken(notify = true, forceRefresh = true)
            val retryToken = t
            if (retryToken.isNullOrBlank()) {
                if (epoch == authEpoch) {
                    _state.update {
                        it.copy(
                            starredLoading = false,
                            starredError = if (token().isNullOrBlank()) null else "星标同步失败：登录续期失败，请检查网络后重试",
                        )
                    }
                }
                return@launch
            }
            result = withContext(Dispatchers.IO) { GitHubApi.starredReposResult(retryToken) }
        }
        if (epoch != authEpoch) return@launch
        if (result.unauthorized) {
            clearExpiredGithubSession("GitHub 登录已失效，请重新登录")
            return@launch
        }
        val paged = result.value
        if (paged == null) {
            _state.update {
                it.copy(
                    starredLoading = false,
                    starredError = when (result.code) {
                        403 -> "星标同步失败：token 没有 public_repo 权限"
                        0 -> "星标同步失败：检查网络后重试"
                        else -> "星标同步失败（状态 ${result.code}）"
                    },
                )
            }
            return@launch
        }
        val public = paged.items.filter {
            it.isPublic && RepoAccessPolicy.isAllowedFullName(it.fullName)
        }.distinctBy { starKey(it.fullName) }
        _state.update { s ->
            s.copy(
                starred = public,
                starredLoaded = true,
                starredLoading = false,
                starredTruncated = paged.truncated,
                starredError = null,
                starStates = public.associate { starKey(it.fullName) to true },
            )
        }
    }
}

/** 查询单个仓库是否已星标，供仓库页按钮使用；失败不覆盖已有状态。 */
fun MainViewModel.refreshStarStatus(fullName: String) {
    val key = starKey(fullName)
    if (!fullName.contains('/')) return
    if (token().isNullOrBlank()) return
    if (_state.value.starPending.contains(key)) return
    val parts = fullName.split('/', limit = 2)
    val epoch = authEpoch
    viewModelScope.launch {
        var t = ensureValidGithubToken(notify = false) ?: return@launch
        if (epoch != authEpoch) return@launch
        var result = withContext(Dispatchers.IO) { GitHubApi.starStatusResult(parts[0], parts[1], t) }
        if (result.unauthorized && epoch == authEpoch) {
            t = ensureValidGithubToken(notify = false, forceRefresh = true) ?: return@launch
            if (epoch != authEpoch) return@launch
            result = withContext(Dispatchers.IO) { GitHubApi.starStatusResult(parts[0], parts[1], t) }
        }
        if (epoch != authEpoch) return@launch
        if (result.unauthorized) {
            clearExpiredGithubSession("GitHub 登录已失效，请重新登录")
            return@launch
        }
        val status = result.value ?: return@launch
        _state.update { s ->
            s.copy(
                starStates = s.starStates + (key to status),
                starred = if (!status) s.starred.filterNot { starKey(it.fullName) == key } else s.starred,
            )
        }
    }
}

/** 星标 / 取消星标；未登录时直接打开原生登录页。 */
fun MainViewModel.toggleStar(fullName: String) {
    if (token().isNullOrBlank()) {
        openLogin()
        return
    }
    if (!fullName.contains('/')) {
        emit("仓库名要写成 owner/repo", true)
        return
    }
    val key = starKey(fullName)
    if (_state.value.starPending.contains(key)) return
    val current = _state.value.starStates[key] ?: _state.value.starred.any { starKey(it.fullName) == key }
    val target = !current
    val parts = fullName.split('/', limit = 2)
    val epoch = authEpoch
    _state.update { it.copy(starPending = it.starPending + key) }
    viewModelScope.launch {
        var t = ensureValidGithubToken(notify = true)
        if (t.isNullOrBlank()) {
            if (epoch == authEpoch) {
                _state.update { it.copy(starPending = it.starPending - key) }
                if (token().isNullOrBlank()) openLogin() else emit("星标操作失败：登录凭据不可用", true)
            }
            return@launch
        }
        if (epoch != authEpoch) return@launch
        val firstToken = t
        var result = withContext(Dispatchers.IO) { GitHubApi.setStarResult(parts[0], parts[1], target, firstToken) }
        if (result.unauthorized && epoch == authEpoch) {
            t = ensureValidGithubToken(notify = true, forceRefresh = true)
            val retryToken = t
            if (retryToken.isNullOrBlank()) {
                if (epoch == authEpoch) {
                    _state.update { it.copy(starPending = it.starPending - key) }
                    if (token().isNullOrBlank()) openLogin() else emit("星标操作失败：登录续期失败，请检查网络后重试", true)
                }
                return@launch
            }
            if (epoch != authEpoch) return@launch
            result = withContext(Dispatchers.IO) { GitHubApi.setStarResult(parts[0], parts[1], target, retryToken) }
        }
        if (epoch != authEpoch) return@launch
        if (result.unauthorized) {
            _state.update { it.copy(starPending = it.starPending - key) }
            clearExpiredGithubSession("GitHub 登录已失效，请重新登录")
            return@launch
        }
        val ok = result.ok
        _state.update { s ->
            if (!ok) {
                s.copy(starPending = s.starPending - key)
            } else {
                val newStars = if (target) {
                    if (s.starred.any { starKey(it.fullName) == key }) s.starred
                    else listOf(GitHubApi.RepoItem(fullName, null, null, null)) + s.starred
                } else {
                    s.starred.filterNot { starKey(it.fullName) == key }
                }
                val currentRepo = s.repoView
                val newRepoView = if (currentRepo != null && starKey(currentRepo.fullName) == key && currentRepo.info != null) {
                    val delta = if (target) 1 else -1
                    currentRepo.copy(info = currentRepo.info.copy(stars = (currentRepo.info.stars + delta).coerceAtLeast(0)))
                } else currentRepo
                s.copy(
                    starStates = s.starStates + (key to target),
                    starred = newStars,
                    starPending = s.starPending - key,
                    repoView = newRepoView,
                )
            }
        }
        if (ok) {
            emit(if (target) "已星标 $fullName" else "已取消星标 $fullName")
        } else {
            val reason = when (result.code) {
                403 -> "token 没有 public_repo 权限"
                0 -> "检查网络后重试"
                else -> "HTTP ${result.code}"
            }
            emit("星标操作失败：$reason", true)
        }
    }
}

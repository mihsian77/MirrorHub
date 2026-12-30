package com.mirrorhub.android

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.text.format.Formatter
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

internal const val PREFS = "mirrorhub"
internal const val KEY_HISTORY = "history"
internal const val MAX_HISTORY = 50
internal const val KEY_FAVORITES = "favorites"
internal const val KEY_EXPORT_FAILURES = "export_failures"
internal const val KEY_PROBE_CACHE = "probe_cache"
internal const val KEY_TRANSLATIONS = "translation_cache"
internal const val KEY_RECENT_SEARCH = "recent_searches"
internal const val KEY_APK_CACHE = "apk_info_cache"
internal const val KEY_DOWNLOAD_QUEUE = "download_queue"
internal const val KEY_WIFI_ONLY = "wifi_only"
internal const val KEY_CONNECTIONS = "connections"
internal const val KEY_PROBE_LOW_DATA = "probe_low_data"
internal const val MAX_TRANSLATIONS = 80
internal const val MAX_RECENT_SEARCH = 8
internal const val TAG_DATE_FALLBACK_LIMIT = 40

/** 收藏检查时命中私有仓库的临时标记：刷新后从收藏列表里剔除。 */
internal const val PRIVATE_FAVORITE_ERROR = "__private_repo_unsupported__"

internal data class LoadedRepo(
    val info: GitHubApi.RepoInfo?,
    val versions: List<GitHubApi.VersionEntry>,
    val truncated: Boolean,
    val tagRefs: List<GitHubApi.TagRef>,
    val readme: String? = null,
    val releaseNextPage: Int = 1,
    val releaseHasMore: Boolean = false,
    val tagNextPage: Int = 1,
    val tagHasMore: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    internal val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    internal var endpoints: List<GitHubApi.ApiEndpoint> = emptyList()
    internal var mirrorCandidates: List<Candidate> = emptyList()
    @Volatile internal var downloadCancelled = false
    @Volatile internal var probeCancelled = false
    internal var probeJob: Job? = null
    internal var nextTaskId = 1L
    @Volatile internal var activeTaskId: Long? = null
    @Volatile internal var pauseRequested = false
    @Volatile internal var cancelRequested = false
    @Volatile internal var updateDownloadRequested = false
    @Volatile internal var snapshotReady = false
    /** 网络从 Wi-Fi 切到移动网络（或开着仅 Wi-Fi 时在移动网络启动）触发的中断 */
    @Volatile internal var wifiPauseRequested = false
    internal var queueRunning = false
    internal var probeCache: Map<String, ProbeResult> = emptyMap()
    @Volatile internal var searchSeq = 0
    @Volatile internal var directProbeSeq = 0L

    internal val store by lazy { MirrorStore(getApplication<Application>()) }
    internal val tagDateCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    internal var snapshotText: String = ""
    @Volatile internal var refreshing = false
    internal val tokenLock = Any()
    internal var loginJob: Job? = null
    /** 当前 Device Flow 设备码，只放内存，不写入状态或磁盘 */
    internal var pendingDeviceCode: String? = null
    internal var tokenRefreshJob: Job? = null
    internal val tokenRefreshMutex = kotlinx.coroutines.sync.Mutex()
    /** 登录身份代次：换账号、退出或保存新 token 时递增，异步星标结果只允许当前代次落地。 */
    @Volatile internal var authEpoch = 0
    @Volatile internal var cachedToken: String? = null
    @Volatile internal var tokenLoaded = false
    internal val connectivity by lazy { getApplication<Application>().getSystemService(ConnectivityManager::class.java) }
    internal val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            viewModelScope.launch { handleNetworkChanged() }
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            viewModelScope.launch { handleNetworkChanged() }
        }

        override fun onLost(network: Network) {
            viewModelScope.launch { handleNetworkChanged() }
        }
    }

    init {
        // 通知栏动作回调要挂在当前 ViewModel 上，进程只有一个下载队列
        DownloadControl.onPause = { pauseDownload() }
        DownloadControl.onCancel = { cancelDownload() }
        loadDownloadQueue()
        loadWifiOnly()
        loadConnections()
        loadProbeLowData()
        loadSnapshot()
        loadHistory()
        loadApkCache()
        loadAppRegistry()
        loadFavorites()
        loadCollections()
        loadToken()
        loadExportDir()
        loadExportFailures()
        loadProbeCache()
        loadTranslationCache()
        loadSearchState()
        val app = getApplication<Application>()
        val packageInfo = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull()
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo?.longVersionCode ?: 0L
        } else {
            @Suppress("DEPRECATION")
            (packageInfo?.versionCode ?: 0).toLong()
        }
        val updateStatus = AppUpdateCenter.status(app)
        _state.update {
            it.copy(
                refreshStatus = PoolRefreshScheduler.status(getApplication()),
                deviceAbis = deviceAbis(),
                appVersion = packageInfo?.versionName.orEmpty(),
                appVersionCode = versionCode,
                androidApi = Build.VERSION.SDK_INT,
                updateLastCheckedAt = updateStatus.checkedAt,
                updateLastAttemptAt = updateStatus.attemptedAt,
                updateLastResult = updateStatus.result,
                updateLastError = updateStatus.error,
            )
        }
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivity?.registerNetworkCallback(request, networkCallback)
        }
        refreshFiles()
        refreshInstalledApps()
    }

    override fun onCleared() {
        DownloadControl.onPause = null
        DownloadControl.onCancel = null
        runCatching { connectivity?.unregisterNetworkCallback(networkCallback) }
        super.onCleared()
    }

    internal fun deviceAbis(): List<String> = Build.SUPPORTED_ABIS.mapNotNull { abi ->
        when {
            abi.startsWith("arm64") -> "arm64"
            abi.startsWith("x86_64") || abi.startsWith("x64") -> "x64"
            abi.startsWith("armeabi") || abi.startsWith("armv7") -> "armv7"
            abi.startsWith("x86") -> "x86"
            else -> null
        }
    }.distinct()

    internal fun loadExportDir() {
        val ctx = getApplication<Application>()
        val tree = ExportDir.tree(ctx)
        _state.update {
            it.copy(
                exportDirName = tree?.let { t -> ExportDir.displayName(ctx, t) },
                exportAuto = ExportDir.auto(ctx),
            )
        }
    }

    /** 选了自定义导出目录（传 null 表示取消） */
    fun setExportTree(uri: Uri?) {
        val ctx = getApplication<Application>()
        uri?.let { ExportDir.persist(ctx, it) }
        ExportDir.save(ctx, uri)
        loadExportDir()
        emit(if (uri == null) "已取消自定义目录，文件只留在应用私有目录" else "下载完成后会复制到所选目录")
    }

    fun setExportAuto(auto: Boolean) {
        val ctx = getApplication<Application>()
        ExportDir.save(ctx, ExportDir.tree(ctx), auto)
        loadExportDir()
    }

    internal fun maybeAutoExport(file: File) {
        val ctx = getApplication<Application>()
        if (!ExportDir.auto(ctx)) return
        val tree = ExportDir.tree(ctx) ?: return
        viewModelScope.launch {
            val where = withContext(Dispatchers.IO) {
                ExportDir.copyTo(ctx, file, tree, FileOpener.mimeOf(file))
            }
            if (where == null) {
                val message = "自动复制失败：目录可能没写权限，可在文件页重试"
                recordExportFailure(file, message)
                emit(message, true)
            } else {
                removeExportFailure(file.absolutePath)
                emit("已复制到 $where")
            }
        }
    }

    /** 让宿主 Activity 弹系统目录选择器 */
    fun requestExportDir() {
        _state.update { it.copy(pickDirSeq = it.pickDirSeq + 1) }
    }

    /** 让宿主 Activity 弹「另存为」 */
    fun requestSaveAs(path: String) {
        _state.update { it.copy(saveAsSeq = it.saveAsSeq + 1, saveAsPath = path) }
    }

    /** 单个文件导出到已选目录；没选目录就先让界面去挑，失败会留在文件页清单里 */
    fun exportFileToDir(path: String) {
        val ctx = getApplication<Application>()
        val tree = ExportDir.tree(ctx)
        if (tree == null) {
            emit("先选一个保存目录", true)
            return
        }
        val file = File(path)
        if (!file.exists()) {
            removeExportFailure(path)
            emit("文件不在了", true)
            return
        }
        viewModelScope.launch {
            val where = withContext(Dispatchers.IO) {
                ExportDir.copyTo(ctx, file, tree, FileOpener.mimeOf(file))
            }
            if (where == null) {
                val message = "导出失败：目录可能没写权限或授权已失效，重选目录后再试"
                recordExportFailure(file, message)
                emit(message, true)
            } else {
                removeExportFailure(path)
                emit("已导出到 $where")
            }
        }
    }

    fun dismissExportFailure(path: String) {
        removeExportFailure(path)
    }

    fun clearExportFailures() {
        persistExportFailures(emptyList())
        _state.update { it.copy(exportFailures = emptyList()) }
        emit("已清空自动复制失败记录")
    }

    internal fun recordExportFailure(file: File, message: String) {
        val rows = listOf(
            ExportFailure(file.name, file.absolutePath, message, System.currentTimeMillis()),
        ) + _state.value.exportFailures.filterNot { it.path == file.absolutePath }
        persistExportFailures(rows)
        _state.update { it.copy(exportFailures = rows) }
    }

    internal fun removeExportFailure(path: String) {
        val before = _state.value.exportFailures
        val rows = before.filterNot { it.path == path }
        if (rows.size == before.size) return
        persistExportFailures(rows)
        _state.update { it.copy(exportFailures = rows) }
    }

    internal fun loadExportFailures() {
        val raw = prefs().getString(KEY_EXPORT_FAILURES, null) ?: return
        val rows = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val path = o.optString("path")
                    if (path.isNotBlank() && File(path).isFile) {
                        add(
                            ExportFailure(
                                name = o.optString("name").ifBlank { File(path).name },
                                path = path,
                                message = o.optString("message"),
                                at = o.optLong("at"),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
        _state.update { it.copy(exportFailures = rows) }
    }

    internal fun persistExportFailures(rows: List<ExportFailure>) {
        val arr = JSONArray()
        rows.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("name", f.name)
                    put("path", f.path)
                    put("message", f.message)
                    put("at", f.at)
                }
            )
        }
        prefs().edit().putString(KEY_EXPORT_FAILURES, arr.toString()).apply()
    }

    /** 单个文件「另存为」到用户临时选的位置 */
    fun exportFileTo(path: String, target: Uri) {
        val ctx = getApplication<Application>()
        val file = File(path)
        if (!file.exists()) {
            emit("文件不在了", true)
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(target)?.use { out ->
                        file.inputStream().use { it.copyTo(out) }
                    } != null
                }.getOrDefault(false)
            }
            val savedName = withContext(Dispatchers.IO) {
                ExportDir.displayNameOf(ctx, target)
            } ?: file.name
            emit(if (ok) "已另存为 $savedName" else "另存失败，换个位置试试", !ok)
        }
    }

    fun selectTab(tab: Int) {
        _state.update {
            it.copy(
                tab = tab,
                authorView = null,
                repoView = null,
                authorOnTop = false,
                lastMessage = null,
                error = null,
            )
        }
    }

    /** 通用提示，带 msgSeq 保证同样文案重复触发也会弹。 */
    fun message(text: String) = emit(text)

    internal fun emit(text: String?, isError: Boolean = false) {
        _state.update {
            it.copy(
                lastMessage = if (isError) null else text,
                error = if (isError) text else null,
                msgSeq = it.msgSeq + 1,
            )
        }
    }

    /**
     * 先读缓存快照，缓存没有或坏了用安装包里那份；读完顺手判断要不要去拉新的。
     * 启动路径不阻塞界面，节点列表先按手里的数据渲染出来。
     */
    internal fun loadSnapshot() {
        viewModelScope.launch {
            val (cache, asset) = withContext(Dispatchers.IO) {
                (store.read() to store.readSignature()) to (readAsset("mirrors.json") to readAsset("mirrors.sig"))
            }
            val (cached, cachedSig) = cache
            val (assetText, assetSig) = asset
            val verifiedCache = cached?.takeIf { PoolRefresh.verifySnapshot(it, cachedSig) }
            if (cached != null && verifiedCache == null) {
                if (PoolRefresh.verifySnapshot(assetText, assetSig)) {
                    withContext(Dispatchers.IO) { store.write(assetText, assetSig) }
                }
                emit("节点缓存缺少有效签名，已改用安装包内置快照")
            }
            val text = PoolRefresh.pickSnapshot(verifiedCache, assetText)
            if (text.isNotBlank()) {
                applySnapshot(text)
            } else {
                loadBootstrapRows()
            }
            maybeRefresh(force = false)
            // 快照读完再启动上次退出时没跑完的排队任务；手动暂停仍等用户点继续，等待 Wi-Fi 的按当前网络决定
            pumpQueue()
            snapshotReady = true
            maybeAutoCheckAppUpdate()
            maybeAutoCheckAppUpdates()
        }
    }

    /** 换上一份新快照：接口节点、下载候选、节点页列表、数据时间一起更新 */
    internal fun applySnapshot(text: String) {
        snapshotText = text
        endpoints = GitHubApi.endpointsFromMirrorsJson(text)
        mirrorCandidates = GitHubApi.candidatesFromMirrorsJson(text)
        val total = mirrorCandidates.size
        // 本机测过的节点保留实测延迟和结论，别被服务端那份旧 latency 覆盖
        val prev = _state.value.nodes.associateBy { it.id }
        val rows = mirrorCandidates
            .sortedWith(compareBy<Candidate>(
                { when (it.rangeOk) { true -> 0; false -> 2; else -> 1 } },
                { it.latencyMs ?: Int.MAX_VALUE },
            ))
            .map { c ->
                val p = prev[c.id]
                val cached = probeCache[c.id]
                val ok = cached?.ok ?: p?.ok
                val latency = if (ok == true) (cached?.latencyMs?.toInt() ?: p?.latencyMs) else null
                NodeRow(
                    id = c.id,
                    url = c.url,
                    urlTemplate = c.urlTemplate,
                    latencyMs = latency,
                    capabilities = c.capabilities,
                    ok = ok,
                    error = if (cached != null) cached.error else p?.error,
                    poolLatencyMs = c.latencyMs,
                    speedBytesPerSec = if (cached != null) cached.speedBytesPerSec else p?.speedBytesPerSec,
                    measuredAt = if (cached != null) cached.at else p?.measuredAt,
                    speedError = if (cached != null) cached.speedError else p?.speedError,
                    apex = c.apex,
                    rangeOk = c.rangeOk,
                    rangeError = c.rangeError,
                    releaseRangeOk = c.releaseRangeOk,
                    releaseRangeError = c.releaseRangeError,
                )
            }
        val at = PoolRefresh.updatedAt(text)
        _state.update { s ->
            s.copy(
                nodes = if (rows.isNotEmpty()) rows else s.nodes,
                dataUpdatedAt = at?.toEpochMilli(),
                dataStale = PoolRefresh.isStale(at, Instant.now()),
                poolTotal = total,
            )
        }
    }

    /**
     * 快照超过 TTL 才拉；force 是节点页上手动点的。
     * 代理节点按延迟升序试，拿到比手上旧的不换，全部失败就继续用缓存。
     */
    internal fun maybeRefresh(force: Boolean) {
        if (refreshing) return
        val current = PoolRefresh.updatedAt(snapshotText)
        if (!force && !PoolRefresh.isStale(current, Instant.now())) return
        refreshing = true
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            try {
                val bootstrap = withContext(Dispatchers.IO) {
                    runCatching { BootstrapLoader.parse(readAsset("bootstrap.json")) }.getOrNull()
                }
                val outcome = SnapshotFetcher.fetch(bootstrap, snapshotText)
                if (outcome.got != null && outcome.gotSig != null) {
                    store.write(outcome.got, outcome.gotSig)
                    applySnapshot(outcome.got)
                    emit("节点数据已更新（${outcome.elapsedMs / 1000.0} 秒，已验签）")
                } else if (force) {
                    // 拉到了但更新时间和本地一样，就是「已最新」，别报成失败
                    if (outcome.rejected && !outcome.sawAny) {
                        emit("节点清单验签失败或缺少签名，已拒绝更新", true)
                    } else if (outcome.sawAny) {
                        emit("已经是最新的一份（${outcome.elapsedMs / 1000.0} 秒）")
                    } else {
                        emit("没连上任何节点，先用手上这份", true)
                    }
                } else if (outcome.rejected && !outcome.sawAny) {
                    emit("节点清单验签失败或缺少签名，已拒绝更新", true)
                }
            } finally {
                refreshing = false
                _state.update { it.copy(refreshing = false) }
            }
        }
    }

    /** 节点页的刷新按钮 */
    fun refreshPool() {
        if (_state.value.probing) {
            emit("正在测速，等它跑完再刷新", true)
            return
        }
        maybeRefresh(force = true)
    }

    internal fun readAsset(name: String): String = runCatching {
        getApplication<Application>().assets.open(name).bufferedReader().use { it.readText() }
    }.getOrDefault("")

    fun onInputChange(value: String) {
        _state.update { it.copy(input = value) }
    }

    /** 首页输入不是完整链接时，按作者 / 项目名模糊搜索；仓库和作者两路并发拉。 */
    fun search(raw: String? = null) = startSearch(raw, remember = true)

    /** 首页主题入口：直接按主题映射的 GitHub 仓库搜索条件查询，不写入最近搜索。 */
    fun searchTheme(themeId: String) {
        val theme = StoreCatalog.theme(themeId) ?: return
        startSearch(theme.query, remember = false)
    }

    private fun startSearch(raw: String?, remember: Boolean) {
        val query = (raw ?: _state.value.input).trim()
        if (query.isEmpty()) {
            emit("输入应用名、owner/repo 或关键词再搜", true)
            return
        }
        val seq = ++searchSeq
        val repoOnly = StoreCatalog.isRepoOnlyQuery(query)
        val recent = if (remember) {
            (listOf(query) + _state.value.recentSearches.filterNot { it.equals(query, true) })
                .take(MAX_RECENT_SEARCH)
                .also { prefs().edit().putString(KEY_RECENT_SEARCH, JSONArray(it).toString()).apply() }
        } else {
            _state.value.recentSearches
        }
        _state.update {
            it.copy(
                input = query,
                searchQuery = query,
                searching = true,
                searchActive = true,
                searchError = null,
                searchRepos = emptyList(),
                searchUsers = emptyList(),
                searchReposPage = 1,
                searchUsersPage = 1,
                searchReposHasMore = false,
                searchUsersHasMore = false,
                searchLoadingMore = false,
                searchLanguage = null,
                searchSort = SEARCH_SORT_BEST,
                searchTab = "repos",
                recentSearches = recent,
            )
        }
        viewModelScope.launch {
            val (repos, users) = withContext(Dispatchers.IO) {
                coroutineScope {
                    val r = async { GitHubApi.searchRepos(query, endpoints, token()) }
                    val u = if (repoOnly) null else async { GitHubApi.searchUsers(query, endpoints, token()) }
                    r.await() to u?.await()
                }
            }
            if (seq != searchSeq) return@launch
            // 当前版本只展示公开仓库：带 token 的搜索也可能返回私有仓库，这里统一剔除；仓库范围策略同样兜底
            val repoItems = (repos?.items ?: emptyList()).filter {
                it.isPublic && RepoAccessPolicy.isAllowedFullName(it.fullName)
            }
            val userItems = if (repoOnly) emptyList() else users?.items ?: emptyList()
            val err = when {
                repos == null && repoOnly ->
                    "仓库搜索失败或触发限流；可在「收藏」页填 GitHub token 提高额度"
                repos == null && users == null ->
                    "没搜到结果：接口请求失败或触发限流；可在「收藏」页填 GitHub token 提高额度"
                repos == null ->
                    "仓库搜索失败或触发限流；用户/组织结果已保留"
                users == null && !repoOnly ->
                    "用户/组织搜索失败或触发限流；仓库结果已保留"
                else -> null
            }
            _state.update { s ->
                if (s.searchQuery != query) s else s.copy(
                    searching = false,
                    searchRepos = repoItems,
                    searchUsers = userItems,
                    searchReposPage = repos?.page ?: 1,
                    searchReposHasMore = repos?.truncated == true,
                    searchUsersHasMore = !repoOnly && users?.truncated == true,
                    searchLoadingMore = false,
                    searchError = err,
                )
            }
        }
    }

    /** 搜索页“加载更多”：按当前标签追加下一页，按名称去重，失败保留已有结果。 */
    fun loadMoreSearch() {
        val s = _state.value
        val query = s.searchQuery.trim()
        if (query.isEmpty() || s.searching || s.searchLoadingMore) return
        val reposTab = s.searchTab == "repos" || StoreCatalog.isRepoOnlyQuery(query)
        if (reposTab && !s.searchReposHasMore) return
        if (!reposTab && !s.searchUsersHasMore) return
        val nextPage = if (reposTab) s.searchReposPage + 1 else s.searchUsersPage + 1
        val seq = searchSeq
        _state.update { it.copy(searchLoadingMore = true, searchError = null) }
        viewModelScope.launch {
            if (reposTab) {
                val page = withContext(Dispatchers.IO) {
                    GitHubApi.searchRepos(query, endpoints, token(), page = nextPage)
                }
                if (seq != searchSeq) return@launch
                _state.update { cur ->
                    if (cur.searchQuery != query || cur.searchLoadingMore != true) cur
                    else if (page == null) cur.copy(
                        searchLoadingMore = false,
                        searchError = "加载更多失败：接口请求失败或触发限流；已有结果已保留",
                    )
                    else {
                        val known = cur.searchRepos.map { it.fullName.lowercase() }.toMutableSet()
                        val merged = cur.searchRepos + page.items.filter {
                            it.isPublic && RepoAccessPolicy.isAllowedFullName(it.fullName) && known.add(it.fullName.lowercase())
                        }
                        cur.copy(
                            searchRepos = merged,
                            searchReposPage = page.page,
                            searchReposHasMore = page.truncated,
                            searchLoadingMore = false,
                            searchError = null,
                        )
                    }
                }
            } else {
                val page = withContext(Dispatchers.IO) {
                    GitHubApi.searchUsers(query, endpoints, token(), page = nextPage)
                }
                if (seq != searchSeq) return@launch
                _state.update { cur ->
                    if (cur.searchQuery != query || cur.searchLoadingMore != true) cur
                    else if (page == null) cur.copy(
                        searchLoadingMore = false,
                        searchError = "加载更多失败：接口请求失败或触发限流；已有结果已保留",
                    )
                    else {
                        val known = cur.searchUsers.map { it.login.lowercase() }.toMutableSet()
                        val merged = cur.searchUsers + page.items.filter { known.add(it.login.lowercase()) }
                        cur.copy(
                            searchUsers = merged,
                            searchUsersPage = nextPage,
                            searchUsersHasMore = page.truncated,
                            searchLoadingMore = false,
                            searchError = null,
                        )
                    }
                }
            }
        }
    }

    fun setSearchTab(tab: String) {
        _state.update { it.copy(searchTab = tab) }
    }

    fun setSearchLanguage(language: String?) {
        _state.update { it.copy(searchLanguage = language) }
    }

    fun setSearchSort(sort: String) {
        _state.update { it.copy(searchSort = sort) }
    }

    fun clearSearch() {
        searchSeq++
        _state.update {
            it.copy(
                searchActive = false,
                searching = false,
                searchQuery = "",
                searchRepos = emptyList(),
                searchUsers = emptyList(),
                searchReposPage = 1,
                searchUsersPage = 1,
                searchReposHasMore = false,
                searchUsersHasMore = false,
                searchLoadingMore = false,
                searchError = null,
                searchLanguage = null,
                searchSort = SEARCH_SORT_BEST,
            )
        }
    }

    internal fun loadSearchState() {
        val raw = prefs().getString(KEY_RECENT_SEARCH, null) ?: return
        val recent = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptyList())
        if (recent.isNotEmpty()) _state.update { it.copy(recentSearches = recent) }
    }

    /** 快照一份都读不出来时，至少把 bootstrap 的 8 个节点列出来 */
    internal fun loadBootstrapRows() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { BootstrapLoader.parse(readAsset("bootstrap.json")) }.getOrNull()
            } ?: return@launch
            val rows = BootstrapLoader.probeOrder(loaded.nodes).map {
                NodeRow(
                    id = it.id,
                    url = it.url,
                    urlTemplate = it.urlTemplate,
                    latencyMs = it.latencyMs,
                    capabilities = listOf("raw"),
                    poolLatencyMs = it.latencyMs,
                )
            }
            _state.update { it.copy(nodes = rows) }
        }
    }

    /** 下载用的候选节点：先按目标该用的能力筛，没匹配的就全量兜底；本机测速过的按排行优先，失败的沉底。 */
    internal fun candidatesFor(target: GitHubUrl): List<Candidate> {
        val cap = LinkBuilder.capabilityFor(target)
        val base = mirrorCandidates.ifEmpty {
            _state.value.nodes.map { it.toCandidate() }
        }
        val matched = base.filter { it.capabilities.isEmpty() || it.capabilities.contains(cap) }
        val use = if (matched.isNotEmpty()) matched else base
        val local = _state.value.nodes.associate { it.id to it.probeRank() }
        return rankCandidatesForDownload(use, local)
    }

    internal fun sortNodes(rows: List<NodeRow>): List<NodeRow> = rows.sortedWith(
        compareBy(
            { it.sortTier() },
            {
                when (_state.value.nodeSort) {
                    "snapshot" -> it.poolLatencyMs ?: Int.MAX_VALUE
                    "speed" -> if (it.speedBytesPerSec != null && it.speedBytesPerSec > 0) -(it.speedBytesPerSec / 1024).toInt() else Int.MAX_VALUE
                    "local" -> it.latencyMs ?: Int.MAX_VALUE
                    else -> probeScore(it.probeRank()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                }
            },
            { it.latencyMs ?: Int.MAX_VALUE },
        )
    )

    fun setNodeFilter(filter: String) {
        _state.update { it.copy(nodeFilter = filter) }
    }

    fun setNodeCap(cap: String?) {
        _state.update { it.copy(nodeCap = cap) }
    }

    fun setNodeQuery(q: String) {
        _state.update { it.copy(nodeQuery = q) }
    }

    fun setNodeSort(sort: String) {
        _state.update { it.copy(nodeSort = sort) }
    }

    fun refreshScheduleStatus() {
        _state.update { it.copy(refreshStatus = PoolRefreshScheduler.status(getApplication())) }
    }

    /** 重新向系统登记周期任务，登记结果直接显示在节点页 */
    fun rescheduleRefresh() {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { PoolRefreshScheduler.schedule(getApplication()) }
            refreshScheduleStatus()
            emit(if (ok) "后台刷新已登记" else "后台刷新登记失败，节点页会显示原因", !ok)
        }
    }

    /**
     * 本机测速：默认延迟 + 512 KB Range 吞吐；开启省流模式时只做 64B 延迟校验。
     * failedOnly=true 只重测上次失败的；singleId 给某个节点单点补测。
     */
    fun probe(failedOnly: Boolean = false, singleId: String? = null) {
        if (_state.value.probing) return
        if (probeJob?.isActive == true) {
            emit("上一次测速还在停止，稍等", true)
            return
        }
        if (_state.value.refreshing) {
            emit("正在刷新节点，稍等一下再测", true)
            return
        }
        val all = mirrorCandidates.ifEmpty {
            _state.value.nodes.map { it.toCandidate() }
        }
        val picked = when {
            singleId != null -> all.filter { it.id == singleId }
            failedOnly -> {
                val failed = _state.value.nodes.filter { it.ok == false }.map { it.id }.toSet()
                all.filter { it.id in failed }
            }
            else -> all
        }
        if (picked.isEmpty()) {
            emit(if (failedOnly) "没有失败的节点要重测" else "没有节点可测", true)
            return
        }
        val candidates = picked.sortedBy { it.latencyMs ?: Int.MAX_VALUE }
        probeCancelled = false
        _state.update { it.copy(probing = true, probeTotal = candidates.size, probeDone = 0) }
        probeJob = viewModelScope.launch {
            try {
                Prober.probeAll(
                    candidates = candidates,
                    concurrency = 6,
                    measureSpeed = !_state.value.probeLowData,
                    shouldCancel = { probeCancelled },
                    onProgress = { done, _ ->
                        _state.update { it.copy(probeDone = done) }
                    },
                    onResult = { r ->
                        if (!probeCancelled) {
                            probeCache = probeCache + (r.id to r)
                            _state.update { s ->
                                s.copy(
                                    nodes = s.nodes.map { row ->
                                        if (row.id != r.id) row else row.copy(
                                            // 失败别留着旧延迟，否则排在前面看着像好节点
                                            latencyMs = if (r.ok) r.latencyMs?.toInt() else null,
                                            ok = r.ok,
                                            error = r.error,
                                            speedBytesPerSec = r.speedBytesPerSec,
                                            measuredAt = r.at,
                                            speedError = r.speedError,
                                        )
                                    },
                                )
                            }
                        }
                    },
                )
                if (!probeCancelled) {
                    persistProbeCache()
                    _state.update { s ->
                        s.copy(
                            probing = false,
                            lastProbeAt = System.currentTimeMillis(),
                            nodes = sortNodes(s.nodes),
                        )
                    }
                }
            } catch (e: CancellationException) {
                _state.update { it.copy(probing = false, probeTotal = 0, probeDone = 0) }
            } catch (e: Exception) {
                _state.update { it.copy(probing = false, probeTotal = 0, probeDone = 0) }
                emit("测速失败：${ProbeFailure.label(e.message)}", true)
            } finally {
                probeJob = null
                if (probeCancelled) {
                    // 停止测速也把已经拿到的结果落盘，下次启动不用重测
                    persistProbeCache()
                    _state.update { it.copy(probing = false, probeTotal = 0, probeDone = 0) }
                }
            }
        }
    }

    fun cancelProbe() {
        if (!_state.value.probing) return
        probeCancelled = true
        probeJob?.cancel()
        _state.update { it.copy(probing = false, probeTotal = 0, probeDone = 0) }
        emit("已停止测速，已测完的结果保留")
    }

    internal fun loadProbeCache() {
        val raw = prefs().getString(KEY_PROBE_CACHE, null) ?: return
        val items = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        ProbeResult(
                            id = id,
                            link = "",
                            ok = o.optBoolean("ok", false),
                            latencyMs = o.optLong("latency", -1L).takeIf { it >= 0 },
                            status = null,
                            error = o.optString("error").ifBlank { null },
                            speedBytesPerSec = o.optLong("speed", -1L).takeIf { it > 0 },
                            speedSampleBytes = o.optLong("sample", 0L),
                            speedError = o.optString("speedError").ifBlank { null },
                            at = o.optLong("at", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        if (items.isEmpty()) return
        probeCache = items.associateBy { it.id }
        _state.update { s ->
            s.copy(
                nodes = s.nodes.map { row ->
                    val c = probeCache[row.id] ?: return@map row
                    row.copy(
                        latencyMs = if (c.ok) c.latencyMs?.toInt() else null,
                        ok = c.ok,
                        error = c.error,
                        speedBytesPerSec = c.speedBytesPerSec,
                        measuredAt = c.at,
                        speedError = c.speedError,
                    )
                },
                lastProbeAt = items.maxOfOrNull { it.at }?.takeIf { it > 0 },
            )
        }
    }

    internal fun persistProbeCache() {
        val arr = JSONArray()
        probeCache.values.sortedBy { it.id }.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("ok", r.ok)
                put("latency", r.latencyMs ?: -1L)
                put("error", r.error ?: "")
                put("speed", r.speedBytesPerSec ?: -1L)
                put("sample", r.speedSampleBytes)
                put("speedError", r.speedError ?: "")
                put("at", r.at)
            })
        }
        prefs().edit().putString(KEY_PROBE_CACHE, arr.toString()).apply()
    }

    fun isFavorited(key: String): Boolean = _state.value.favorites.any { it.key == key }

    /** 仓库页直接收藏/取消，省得回收藏页再手输一遍。 */
    fun toggleRepoFavorite(fullName: String) {
        val key = "repo:$fullName"
        if (isFavorited(key)) {
            removeFavorite(key)
            return
        }
        val parts = fullName.split('/', limit = 2)
        if (parts.size < 2) return
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { GitHubApi.repoInfo(parts[0], parts[1], endpoints, token()) }
            if (info != null && !info.isPublic) {
                emit("私有仓库暂不支持收藏，当前只显示公开仓库", true)
                return@launch
            }
            val (tag, rel) = withContext(Dispatchers.IO) {
                coroutineScope {
                    val t = async { GitHubApi.latestTag(parts[0], parts[1], endpoints, token()) }
                    val r = async { GitHubApi.latestReleaseTag(parts[0], parts[1], endpoints, token()) }
                    t.await() to r.await()
                }
            }
            val list = _state.value.favorites + Favorite(
                key = key,
                type = "repo",
                name = fullName,
                baselineAt = System.currentTimeMillis(),
                knownTag = tag,
                updates = emptyList(),
                checkedAt = 0,
                error = null,
                knownReleaseTag = rel,
            )
            saveFavorites(list)
            _state.update {
                it.copy(
                    favorites = list,
                    favMessage = if (tag == null && rel == null) "已收藏，没拿到当前 tag，下次刷新先记基线" else "已收藏",
                )
            }
            emit(if (tag == null) "已收藏，没拿到当前 tag" else "已收藏 $fullName")
        }
    }

    /** 翻译接口都不可用时，把原文交给用户自备的翻译应用；系统选择器决定发去哪 */
    fun shareText(text: String, chooserTitle: String = "用其他应用翻译") {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            val chooser = Intent.createChooser(send, chooserTitle)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication<Application>().startActivity(chooser)
        }.onFailure { emit("没有能接收文本的应用，可以先复制原文", true) }
    }

    fun openInBrowser(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication<Application>().startActivity(intent)
        } catch (e: Exception) {
            emit("没有能打开这个链接的应用", true)
        }
    }

    internal fun prefs() = getApplication<Application>()
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    internal fun loadApkCache() {
        val raw = prefs().getString(KEY_APK_CACHE, null) ?: return
        val cache = decodeApkCache(raw) ?: return
        _state.update { it.copy(apkCache = cache) }
    }

    internal fun saveApkCache(cache: Map<String, ApkInfo>) {
        prefs().edit().putString(KEY_APK_CACHE, encodeApkCache(cache)).apply()
    }

    internal fun loadDownloadQueue() {
        val raw = prefs().getString(KEY_DOWNLOAD_QUEUE, null) ?: return
        val tasks = try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optLong("id", 0L)
                    val url = o.optString("url")
                    if (id <= 0L || url.isBlank()) continue
                    val status = o.optString("status")
                    if (status !in setOf("queued", "running", "paused")) continue
                    val kind = o.optString("kind").ifBlank {
                        if (runCatching { GitHubUrl.parse(url).kind }.getOrNull() == GitHubUrl.Kind.DIRECT) KIND_DIRECT
                        else KIND_GITHUB
                    }
                    add(
                        DownloadTask(
                            id = id,
                            url = url,
                            title = o.optString("title").ifBlank { DownloadFiles.sanitize(url.substringAfterLast('/')) },
                            kind = kind,
                            expectedSha256 = o.optString("expectedSha256").ifBlank { null },
                            status = status,
                            progressBytes = o.optLong("progressBytes", 0L).coerceAtLeast(0L),
                            totalBytes = o.optLong("totalBytes", -1L).takeIf { it > 0 },
                            speedBytes = 0,
                            nodeId = null,
                            error = o.optString("error").ifBlank { null },
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            expectedBytes = o.optLong("expectedBytes", -1L).takeIf { it > 0 },
                            targetPath = o.optString("targetPath").ifBlank { null },
                            pausedByWifi = o.optBoolean("pausedByWifi", false),
                            appUpdatePackage = o.optString("appUpdatePackage").ifBlank { null },
                        )
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        if (tasks.isEmpty()) return
        nextTaskId = maxOf(nextTaskId, (tasks.maxOfOrNull { it.id } ?: 0L) + 1L)
        val restored = tasks.mapNotNull { t ->
            val targetPath = t.targetPath
            // 上次进程退出前已经下完但队列还没删掉的任务，不再重复列出
            if (!targetPath.isNullOrBlank() && File(targetPath).exists()) return@mapNotNull null
            val part = targetPath?.takeIf { it.isNotBlank() }?.let { DownloadFiles.partFile(File(it)) }
            val keptBytes = if (part != null && DownloadFiles.isCompatible(part, t.url, t.expectedSha256)) {
                DownloadFiles.resumableBytes(part)
            } else 0L
            when (t.status) {
                "running" -> {
                    val hasPart = keptBytes > 0
                    t.copy(
                        status = "paused",
                        pausedByWifi = false,
                        progressBytes = keptBytes,
                        speedBytes = 0,
                        nodeId = null,
                        error = if (hasPart) "上次退出时下载中断，已保留进度，点继续续传" else "上次退出时下载中断，点继续重新开始",
                    )
                }
                "queued" -> t.copy(speedBytes = 0, nodeId = null, pausedByWifi = false)
                "paused" -> t.copy(
                    progressBytes = if (keptBytes > 0) keptBytes else t.progressBytes,
                    speedBytes = 0,
                    nodeId = null,
                    error = if (t.pausedByWifi && t.error.isNullOrBlank()) "等待 Wi-Fi 后自动继续" else t.error,
                )
                else -> null
            }
        }
        val blocked = restored.filter { it.isBlockedByPolicy() }
        blocked.forEach { discardTaskPart(it) }
        val allowed = restored.filterNot { it in blocked }
        _state.update { it.copy(downloadQueue = allowed) }
        persistQueue()
    }

    internal fun persistQueue() {
        val arr = JSONArray()
        _state.value.downloadQueue.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("url", t.url)
                put("title", t.title)
                put("kind", t.kind)
                put("expectedSha256", t.expectedSha256 ?: "")
                put("expectedBytes", t.expectedBytes ?: -1L)
                put("status", t.status)
                put("progressBytes", t.progressBytes)
                put("totalBytes", t.totalBytes ?: -1L)
                put("error", t.error ?: "")
                put("createdAt", t.createdAt)
                put("targetPath", t.targetPath ?: "")
                put("pausedByWifi", t.pausedByWifi)
                put("appUpdatePackage", t.appUpdatePackage ?: "")
            })
        }
        prefs().edit().putString(KEY_DOWNLOAD_QUEUE, arr.toString()).apply()
    }

    internal fun loadHistory() {
        val raw = prefs().getString(KEY_HISTORY, null) ?: return
        val rows = try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        HistoryRow(
                            title = o.optString("title"),
                            url = o.optString("url"),
                            file = o.optString("file"),
                            bytes = o.optLong("bytes"),
                            nodeId = o.optString("nodeId").ifBlank { null },
                            at = o.optLong("at"),
                            ok = o.optBoolean("ok", true),
                            error = o.optString("error").ifBlank { null },
                            sha256 = o.optString("sha256").ifBlank { null },
                            expectedSha256 = o.optString("expectedSha256").ifBlank { null },
                            route = o.optJSONArray("route")?.let { arr ->
                                buildList {
                                    for (j in 0 until arr.length()) {
                                        val v = arr.optString(j)
                                        if (v.isNotBlank()) add(v)
                                    }
                                }
                            } ?: emptyList(),
                        )
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        _state.update { it.copy(history = rows) }
    }

    /** 鉴权只直连 api.github.com，校验当前输入（未输入则用已保存 token）。 */
    fun checkToken() {
        if (_state.value.tokenChecking) return
        val input = _state.value.tokenInput.trim()
        val candidate = input.ifBlank { token().orEmpty() }
        if (candidate.isBlank()) {
            _state.update { it.copy(tokenCheck = GitHubApi.TokenCheck(false, message = "先输入或保存 token")) }
            emit("先输入或保存 token", true)
            return
        }
        _state.update { it.copy(tokenChecking = true, tokenCheck = null) }
        viewModelScope.launch {
            val effective = if (input.isBlank() && _state.value.githubAuthMode == "oauth") {
                ensureValidGithubToken(notify = true)
            } else candidate
            if (effective.isNullOrBlank()) {
                _state.update {
                    it.copy(
                        tokenChecking = false,
                        tokenCheck = GitHubApi.TokenCheck(false, message = "GitHub 登录已过期，请重新登录"),
                    )
                }
                return@launch
            }
            var result = withContext(Dispatchers.IO) { GitHubApi.checkToken(effective) }
            var refreshedToken: String? = null
            if (!result.ok && result.unauthorized && input.isBlank() && _state.value.githubAuthMode == "oauth") {
                refreshedToken = ensureValidGithubToken(notify = true, forceRefresh = true)
                if (!refreshedToken.isNullOrBlank()) {
                    result = withContext(Dispatchers.IO) { GitHubApi.checkToken(refreshedToken) }
                }
            }
            if (!result.ok && result.unauthorized && input.isBlank() && _state.value.githubAuthMode == "oauth" &&
                (token().isNullOrBlank() || refreshedToken != null)
            ) {
                _state.update { it.copy(tokenChecking = false) }
                clearExpiredGithubSession("GitHub 登录已失效，请重新登录")
                return@launch
            }
            _state.update { it.copy(tokenChecking = false, tokenCheck = result) }
            if (result.ok) {
                val stored = token()
                if (stored != null && effective == stored) {
                    val mode = if (_state.value.githubAuthMode == "oauth") "oauth" else "pat"
                    prefs().edit().putString(KEY_GITHUB_AUTH, mode).apply {
                        if (!result.login.isNullOrBlank()) putString(KEY_GITHUB_LOGIN, result.login) else remove(KEY_GITHUB_LOGIN)
                    }.apply()
                    _state.update { it.copy(githubAuthMode = mode, githubLogin = result.login) }
                    if (!_state.value.starredLoaded && !_state.value.starredLoading) refreshStars()
                }
                val quota = if (result.remaining != null && result.limit != null) {
                    "，API 额度 ${result.remaining}/${result.limit}"
                } else ""
                emit("token 有效：${result.login ?: "已登录"}$quota")
            } else {
                emit(result.message ?: "token 校验失败", true)
            }
        }
    }

    fun checkAppUpdate() {
        checkAppUpdateInternal(silent = false, downloadIfNewer = false)
    }

    /** 启动或后台静默检查；手动点检查时把错误和「已是最新」提示出来。 */
    internal fun checkAppUpdateInternal(silent: Boolean, downloadIfNewer: Boolean) {
        if (_state.value.updateChecking) {
            if (downloadIfNewer) updateDownloadRequested = true
            return
        }
        _state.update { it.copy(updateChecking = true, updateError = null) }
        viewModelScope.launch {
            val release = withContext(Dispatchers.IO) {
                // 更新元数据走独立服务入口，不携带用户 Token，也不依赖 GitHub API 镜像
                runCatching { GitHubApi.latestAppRelease() }.getOrNull()
            }
            if (release == null) {
                val wantedDownload = downloadIfNewer || updateDownloadRequested
                updateDownloadRequested = false
                val now = System.currentTimeMillis()
                val app = getApplication<Application>()
                val message = AppUpdateCenter.CHECK_FAILED_MESSAGE
                AppUpdateCenter.recordFailure(app, now, message)
                _state.update {
                    it.copy(
                        updateChecking = false,
                        updateError = if (silent && !wantedDownload) null else message,
                        updateLastAttemptAt = now,
                        updateLastResult = "检查失败",
                        updateLastError = message,
                    )
                }
                if (!silent || wantedDownload) emit("检查更新失败：没拉到最新 Release", true)
                return@launch
            }
            val now = System.currentTimeMillis()
            val newer = GitHubApi.isNewerVersion(release.version, _state.value.appVersion)
            val result = if (newer) "发现新版本 v${GitHubApi.normalizeVersion(release.version)}" else "已是最新版本"
            AppUpdateCenter.recordSuccess(getApplication(), now, result)
            _state.update {
                it.copy(
                    updateChecking = false,
                    updateInfo = release,
                    updateAvailable = newer,
                    updateError = null,
                    updateLastCheckedAt = now,
                    updateLastAttemptAt = now,
                    updateLastResult = result,
                    updateLastError = null,
                )
            }
            if (newer) {
                notifyUpdateIfNeeded(release)
                if (downloadIfNewer || updateDownloadRequested) {
                    updateDownloadRequested = false
                    downloadAppUpdate()
                } else if (!silent) {
                    emit("发现新版本 ${release.tagName}")
                }
            } else {
                updateDownloadRequested = false
                if (!silent) emit("当前已经是最新版本（最新 ${release.tagName}）")
            }
        }
    }

    /** 距上次检查超过 6 小时才在启动时静默查一次，避免每次切回应用都打接口。 */
    internal fun maybeAutoCheckAppUpdate() {
        // 点更新通知冷启动时，快照还没读完就把请求挂起，等 API 节点就绪再拉 Release
        if (updateDownloadRequested) {
            checkAppUpdateInternal(silent = true, downloadIfNewer = true)
            return
        }
        val app = getApplication<Application>()
        if (!UpdatePolicy.shouldAutoCheck(AppUpdateCenter.lastCheckedAt(app), System.currentTimeMillis())) return
        checkAppUpdateInternal(silent = true, downloadIfNewer = false)
    }

    internal fun notifyUpdateIfNeeded(release: GitHubApi.AppUpdate) {
        val app = getApplication<Application>()
        if (!UpdatePolicy.shouldNotify(release.version, _state.value.appVersion, AppUpdateCenter.lastNotifiedVersion(app))) return
        if (AppUpdateCenter.notifyAvailable(app, release)) {
            AppUpdateCenter.markNotified(app, release.version)
        }
    }

    /** 通知栏点击或授权通知权限后，补发当前已发现版本的通知。 */
    fun onUpdateNotificationPermissionGranted() {
        val u = _state.value.updateInfo ?: return
        if (_state.value.updateAvailable) notifyUpdateIfNeeded(u)
    }

    /** 通知栏点进来：没有现成版本信息就静默拉一次，拉到新版本后直接进下载队列。 */
    fun onUpdateNotificationDownload() {
        val u = _state.value.updateInfo
        if (u != null && GitHubApi.isNewerVersion(u.version, _state.value.appVersion)) {
            downloadAppUpdate()
            return
        }
        if (!snapshotReady) {
            updateDownloadRequested = true
            return
        }
        checkAppUpdateInternal(silent = true, downloadIfNewer = true)
    }

    /** 下载更新包走正常下载队列与校验，完成后自动交给系统安装器。 */
    fun downloadAppUpdate() {
        val u = _state.value.updateInfo ?: return
        if (!GitHubApi.isNewerVersion(u.version, _state.value.appVersion)) return
        val digest = FileHash.normalizeSha256(u.digest)
        if (digest == null) {
            emit("发布页缺少 SHA-256 摘要，已停用应用内自动更新；请手动下载并核对摘要", true)
            return
        }
        downloadAsset(u.downloadUrl, u.assetName, digest, u.assetSize)
        emit("开始下载更新 ${u.tagName}；完成后核对摘要并交给系统安装器")
    }

    internal fun token(): String? = synchronized(tokenLock) {
        if (!tokenLoaded) {
            cachedToken = TokenStore.read(getApplication())
            tokenLoaded = true
        }
        cachedToken
    }

    internal fun loadToken() {
        val has = !token().isNullOrBlank()
        val p = prefs()
        val savedMode = p.getString(KEY_GITHUB_AUTH, null).orEmpty()
        val login = p.getString(KEY_GITHUB_LOGIN, null)
        val mode = if (!has) "none" else if (savedMode == "oauth" || savedMode == "pat") savedMode else "pat"
        _state.update {
            it.copy(
                tokenSaved = has,
                githubAuthMode = mode,
                githubLogin = if (has) login?.takeIf { name -> name.isNotBlank() } else null,
            )
        }
        if (has) refreshStars()
    }

    fun onTokenInputChange(value: String) {
        _state.update { it.copy(tokenInput = value, tokenCheck = null) }
    }

    fun saveToken() {
        val v = _state.value.tokenInput.trim()
        if (v.isEmpty()) {
            clearToken()
            return
        }
        tokenRefreshJob?.cancel()
        tokenRefreshJob = null
        if (v.any { it.isWhitespace() }) {
            emit("token 里不能有空格或换行，重新复制一次", true)
            return
        }
        val saved = synchronized(tokenLock) {
            if (!TokenStore.save(getApplication(), v)) {
                false
            } else {
                authEpoch += 1
                cachedToken = v
                tokenLoaded = true
                true
            }
        }
        if (!saved) {
            emit("保存失败：系统密钥库不可用，token 没有落盘", true)
            return
        }
        prefs().edit().putString(KEY_GITHUB_AUTH, "pat").remove(KEY_GITHUB_LOGIN).apply()
        _state.update {
            it.copy(
                tokenSaved = true,
                tokenInput = "",
                tokenCheck = null,
                githubAuthMode = "pat",
                githubLogin = null,
                starred = emptyList(),
                starredLoaded = false,
                starredLoading = false,
                starredTruncated = false,
                starredError = null,
                starStates = emptyMap(),
                starPending = emptySet(),
            )
        }
        emit("token 已保存；之后接口请求只直连 api.github.com")
        refreshStars()
    }

    fun clearToken() {
        loginJob?.cancel()
        loginJob = null
        pendingDeviceCode = null
        tokenRefreshJob?.cancel()
        tokenRefreshJob = null
        val wasOauth = _state.value.githubAuthMode == "oauth"
        synchronized(tokenLock) {
            authEpoch += 1
            TokenStore.clear(getApplication())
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
        emit(if (wasOauth) "已退出 GitHub，本机凭据已清除" else "已清除本机保存的 token")
    }

    fun onFavInputChange(value: String) {
        _state.update { it.copy(favInput = value, favMessage = null) }
    }

    fun addFavorite() {
        val s = _state.value
        val target = FavoriteTarget.parse(s.favInput)
        if (target == null) {
            _state.update { it.copy(favMessage = "认不出这个地址，写 owner、owner/repo 或 github.com 链接") }
            return
        }
        val (type, name) = target
        val key = "$type:$name"
        if (s.favorites.any { it.key == key }) {
            _state.update { it.copy(favMessage = "已经在收藏里了") }
            return
        }
        viewModelScope.launch {
            val (knownTag, knownRelease) = if (type == "repo") {
                val parts = name.split('/', limit = 2)
                val info = withContext(Dispatchers.IO) { GitHubApi.repoInfo(parts[0], parts[1], endpoints, token()) }
                if (info != null && !info.isPublic) {
                    _state.update { it.copy(favMessage = "私有仓库暂不支持收藏，当前只显示公开仓库") }
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    coroutineScope {
                        val t = async { GitHubApi.latestTag(parts[0], parts[1], endpoints, token()) }
                        val r = async { GitHubApi.latestReleaseTag(parts[0], parts[1], endpoints, token()) }
                        t.await() to r.await()
                    }
                }
            } else null to null
            val list = s.favorites + Favorite(
                key = key,
                type = type,
                name = name,
                baselineAt = System.currentTimeMillis(),
                knownTag = knownTag,
                updates = emptyList(),
                checkedAt = 0,
                error = null,
                knownReleaseTag = knownRelease,
            )
            saveFavorites(list)
            val msg = if (type == "repo" && knownTag == null && knownRelease == null) {
                "已收藏，但没拿到当前 tag，下次刷新先记基线"
            } else {
                "已收藏"
            }
            _state.update { it.copy(favorites = list, favInput = "", favMessage = msg) }
        }
    }

    fun removeFavorite(key: String) {
        val list = _state.value.favorites.filterNot { it.key == key }
        saveFavorites(list)
        _state.update { it.copy(favorites = list, favMessage = "已取消收藏") }
    }

    fun refreshFavorites() {
        if (_state.value.favChecking) return
        viewModelScope.launch {
            _state.update { it.copy(favChecking = true, favMessage = null) }
            val snapshot = _state.value.favorites
            val checked = withContext(Dispatchers.IO) {
                // 收藏多的时候串行检查要排很久，限 4 路并发
                coroutineScope {
                    val gate = kotlinx.coroutines.sync.Semaphore(4)
                    snapshot
                        .map { fav -> async { gate.withPermit { checkOne(fav) } } }
                        .awaitAll()
                }
            }
            val updated = checked.filterNot { it.error == PRIVATE_FAVORITE_ERROR }
            val removed = checked.size - updated.size
            saveFavorites(updated)
            _state.update {
                it.copy(
                    favorites = updated,
                    favChecking = false,
                    favMessage = if (removed > 0) "已移除 $removed 个私有仓库收藏，当前只显示公开仓库" else it.favMessage,
                )
            }
        }
    }

    internal fun checkOne(fav: Favorite): Favorite {
        val now = System.currentTimeMillis()
        return try {
            if (fav.isAuthor) checkAuthor(fav, now) else checkRepo(fav, now)
        } catch (e: Exception) {
            fav.copy(error = e.message ?: "请求失败", checkedAt = now)
        }
    }

    internal fun checkAuthor(fav: Favorite, now: Long): Favorite {
        val batch = GitHubApi.ownerReposBatch(fav.name, endpoints, token())
        val repos = batch.items.filter { it.isPublic && RepoAccessPolicy.isAllowedFullName(it.fullName) }
        if (repos.isEmpty()) {
            return if (batch.failed) {
                fav.copy(error = "没拉到仓库列表，接口请求失败或限流", checkedAt = now)
            } else {
                fav.copy(updates = emptyList(), error = "该作者暂无开放范围内的仓库", checkedAt = now)
            }
        }
        val since = Instant.ofEpochSecond(fav.baselineAt / 1000).toString()
        val fresh = repos.mapNotNull { r ->
            if (r.isFork) return@mapNotNull null
            val created = r.createdAt ?: return@mapNotNull null
            if (created.compareTo(since) > 0) r.fullName else null
        }
        return fav.copy(updates = fresh, error = null, checkedAt = now)
    }

    internal fun checkRepo(fav: Favorite, now: Long): Favorite {
        if (RepoAccessPolicy.isBlockedFullName(fav.name)) {
            return fav.copy(error = RepoAccessPolicy.BLOCKED_MESSAGE, checkedAt = now)
        }
        val parts = fav.name.split('/', limit = 2)
        if (parts.size < 2) return fav.copy(error = "项目名要写成 owner/repo", checkedAt = now)
        val info = GitHubApi.repoInfo(parts[0], parts[1], endpoints, token())
        if (info != null && !info.isPublic) return fav.copy(error = PRIVATE_FAVORITE_ERROR, checkedAt = now)
        val tag = GitHubApi.latestTag(parts[0], parts[1], endpoints, token())
        val release = GitHubApi.latestReleaseTag(parts[0], parts[1], endpoints, token())
        if (tag == null && release == null) {
            return fav.copy(error = "没拉到 tag 和 Release，可能项目没发布过，或者接口请求失败", checkedAt = now)
        }
        val result = FavoriteCheck.repo(fav.knownTag, fav.knownReleaseTag, tag, release)
        return fav.copy(
            knownTag = result.knownTag,
            knownReleaseTag = result.knownReleaseTag,
            updates = result.updates,
            error = null,
            checkedAt = now,
        )
    }

    internal fun loadFavorites() {
        val raw = prefs().getString(KEY_FAVORITES, null) ?: return
        val list = try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val ups = o.optJSONArray("updates")
                    val updates = buildList {
                        if (ups != null) for (j in 0 until ups.length()) add(ups.getString(j))
                    }
                    add(
                        Favorite(
                            key = o.optString("key"),
                            type = o.optString("type"),
                            name = o.optString("name"),
                            baselineAt = o.optLong("baselineAt"),
                            knownTag = o.optString("knownTag").ifBlank { null },
                            updates = updates,
                            checkedAt = o.optLong("checkedAt"),
                            error = o.optString("error").ifBlank { null },
                            knownReleaseTag = o.optString("knownReleaseTag").ifBlank { null },
                        )
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        _state.update { it.copy(favorites = list) }
    }

    internal fun saveFavorites(list: List<Favorite>) {
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(JSONObject().apply {
                put("key", f.key)
                put("type", f.type)
                put("name", f.name)
                put("baselineAt", f.baselineAt)
                put("knownTag", f.knownTag ?: "")
                put("knownReleaseTag", f.knownReleaseTag ?: "")
                put("checkedAt", f.checkedAt)
                put("updates", JSONArray(f.updates))
                put("error", f.error ?: "")
            })
        }
        prefs().edit().putString(KEY_FAVORITES, arr.toString()).apply()
    }

    internal fun addHistory(row: HistoryRow) {
        // 同一个链接的旧失败记录不保留，重试失败只留最新一条
        val kept = _state.value.history.filterNot { !it.ok && it.url == row.url }
        val rows = (listOf(row) + kept).take(MAX_HISTORY)
        persistHistory(rows)
        _state.update { it.copy(history = rows) }
    }

    internal fun historyJson(rows: List<HistoryRow>): String {
        val arr = JSONArray()
        rows.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("title", r.title)
                    put("url", r.url)
                    put("file", r.file)
                    put("bytes", r.bytes)
                    put("nodeId", r.nodeId ?: "")
                    put("at", r.at)
                    put("ok", r.ok)
                    put("error", r.error ?: "")
                    put("sha256", r.sha256 ?: "")
                    put("expectedSha256", r.expectedSha256 ?: "")
                    put("route", JSONArray(r.route))
                }
            )
        }
        return arr.toString()
    }

    internal fun persistHistory(rows: List<HistoryRow>) {
        prefs().edit().putString(KEY_HISTORY, historyJson(rows)).apply()
    }
}

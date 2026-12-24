package io.github.mihsian77.mirrorhub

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

private const val PREFS = "mirrorhub"
private const val KEY_HISTORY = "history"
private const val MAX_HISTORY = 50
private const val KEY_FAVORITES = "favorites"
private const val KEY_EXPORT_FAILURES = "export_failures"
private const val KEY_PROBE_CACHE = "probe_cache"
private const val KEY_TRANSLATIONS = "translation_cache"
private const val KEY_RECENT_SEARCH = "recent_searches"
private const val KEY_DOWNLOAD_QUEUE = "download_queue"
private const val KEY_WIFI_ONLY = "wifi_only"
private const val KEY_CONNECTIONS = "connections"
private const val KEY_PROBE_LOW_DATA = "probe_low_data"
private const val MAX_TRANSLATIONS = 80
private const val MAX_RECENT_SEARCH = 8
private const val TAG_DATE_FALLBACK_LIMIT = 40

/** 收藏检查时命中私有仓库的临时标记：刷新后从收藏列表里剔除。 */
private const val PRIVATE_FAVORITE_ERROR = "__private_repo_unsupported__"

private data class LoadedRepo(
    val info: GitHubApi.RepoInfo?,
    val versions: List<GitHubApi.VersionEntry>,
    val truncated: Boolean,
    val tagRefs: List<GitHubApi.TagRef>,
    val readme: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    private var endpoints: List<GitHubApi.ApiEndpoint> = emptyList()
    private var mirrorCandidates: List<Candidate> = emptyList()
    @Volatile private var downloadCancelled = false
    @Volatile private var probeCancelled = false
    private var probeJob: Job? = null
    private var nextTaskId = 1L
    @Volatile private var activeTaskId: Long? = null
    @Volatile private var pauseRequested = false
    @Volatile private var cancelRequested = false
    @Volatile private var updateDownloadRequested = false
    @Volatile private var snapshotReady = false
    /** 网络从 Wi-Fi 切到移动网络（或开着仅 Wi-Fi 时在移动网络启动）触发的中断 */
    @Volatile private var wifiPauseRequested = false
    private var queueRunning = false
    private var probeCache: Map<String, ProbeResult> = emptyMap()
    @Volatile private var searchSeq = 0

    private val store by lazy { MirrorStore(getApplication<Application>()) }
    private val tagDateCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var snapshotText: String = ""
    @Volatile private var refreshing = false
    private val tokenLock = Any()
    @Volatile private var cachedToken: String? = null
    @Volatile private var tokenLoaded = false
    private val connectivity by lazy { getApplication<Application>().getSystemService(ConnectivityManager::class.java) }
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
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
        loadFavorites()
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
    }

    override fun onCleared() {
        DownloadControl.onPause = null
        DownloadControl.onCancel = null
        runCatching { connectivity?.unregisterNetworkCallback(networkCallback) }
        super.onCleared()
    }

    private fun deviceAbis(): List<String> = Build.SUPPORTED_ABIS.mapNotNull { abi ->
        when {
            abi.startsWith("arm64") -> "arm64"
            abi.startsWith("x86_64") || abi.startsWith("x64") -> "x64"
            abi.startsWith("armeabi") || abi.startsWith("armv7") -> "armv7"
            abi.startsWith("x86") -> "x86"
            else -> null
        }
    }.distinct()

    private fun loadExportDir() {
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

    private fun maybeAutoExport(file: File) {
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

    private fun recordExportFailure(file: File, message: String) {
        val rows = listOf(
            ExportFailure(file.name, file.absolutePath, message, System.currentTimeMillis()),
        ) + _state.value.exportFailures.filterNot { it.path == file.absolutePath }
        persistExportFailures(rows)
        _state.update { it.copy(exportFailures = rows) }
    }

    private fun removeExportFailure(path: String) {
        val before = _state.value.exportFailures
        val rows = before.filterNot { it.path == path }
        if (rows.size == before.size) return
        persistExportFailures(rows)
        _state.update { it.copy(exportFailures = rows) }
    }

    private fun loadExportFailures() {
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

    private fun persistExportFailures(rows: List<ExportFailure>) {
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

    private fun emit(text: String?, isError: Boolean = false) {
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
    private fun loadSnapshot() {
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
        }
    }

    /** 换上一份新快照：接口节点、下载候选、节点页列表、数据时间一起更新 */
    private fun applySnapshot(text: String) {
        snapshotText = text
        endpoints = GitHubApi.endpointsFromMirrorsJson(text)
        mirrorCandidates = GitHubApi.candidatesFromMirrorsJson(text)
        val total = mirrorCandidates.size
        // 本机测过的节点保留实测延迟和结论，别被服务端那份旧 latency 覆盖
        val prev = _state.value.nodes.associateBy { it.id }
        val rows = mirrorCandidates
            .sortedBy { it.latencyMs ?: Int.MAX_VALUE }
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
    private fun maybeRefresh(force: Boolean) {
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

    private fun readAsset(name: String): String = runCatching {
        getApplication<Application>().assets.open(name).bufferedReader().use { it.readText() }
    }.getOrDefault("")

    fun onInputChange(value: String) {
        _state.update { it.copy(input = value) }
    }

    /** 首页输入不是完整链接时，按作者 / 项目名模糊搜索；仓库和作者两路并发拉。 */
    fun search(raw: String? = null) {
        val query = (raw ?: _state.value.input).trim()
        if (query.isEmpty()) {
            emit("输入作者名或项目名再搜", true)
            return
        }
        val seq = ++searchSeq
        val recent = (listOf(query) + _state.value.recentSearches.filterNot { it.equals(query, true) })
            .take(MAX_RECENT_SEARCH)
        prefs().edit().putString(KEY_RECENT_SEARCH, JSONArray(recent).toString()).apply()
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
                recentSearches = recent,
            )
        }
        viewModelScope.launch {
            val (repos, users) = withContext(Dispatchers.IO) {
                coroutineScope {
                    val r = async { GitHubApi.searchRepos(query, endpoints, token()) }
                    val u = async { GitHubApi.searchUsers(query, endpoints, token()) }
                    r.await() to u.await()
                }
            }
            if (seq != searchSeq) return@launch
            // 当前版本只展示公开仓库：带 token 的搜索也可能返回私有仓库，这里统一剔除
            val repoItems = (repos?.items ?: emptyList()).filter { it.isPublic }
            val userItems = users?.items ?: emptyList()
            val err = if (repos == null && users == null) {
                "没搜到结果：接口请求失败或触发限流；可在「收藏」页填 GitHub token 提高额度"
            } else null
            _state.update { s ->
                if (s.searchQuery != query) s else s.copy(
                    searching = false,
                    searchRepos = repoItems,
                    searchUsers = userItems,
                    searchReposHasMore = repos?.truncated == true,
                    searchUsersHasMore = users?.truncated == true,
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
        val reposTab = s.searchTab == "repos"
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
                        val merged = cur.searchRepos + page.items.filter { it.isPublic && known.add(it.fullName.lowercase()) }
                        cur.copy(
                            searchRepos = merged,
                            searchReposPage = nextPage,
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

    private fun loadSearchState() {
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
    private fun loadBootstrapRows() {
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
    private fun candidatesFor(target: GitHubUrl): List<Candidate> {
        val cap = LinkBuilder.capabilityFor(target)
        val base = mirrorCandidates.ifEmpty {
            _state.value.nodes.map { Candidate(it.id, it.url, it.urlTemplate, it.latencyMs, it.capabilities) }
        }
        val matched = base.filter { it.capabilities.isEmpty() || it.capabilities.contains(cap) }
        val use = if (matched.isNotEmpty()) matched else base
        val local = _state.value.nodes.associate {
            it.id to ProbeRank(it.ok, it.latencyMs, it.speedBytesPerSec)
        }
        return rankCandidatesForDownload(use, local)
    }

    private fun sortNodes(rows: List<NodeRow>): List<NodeRow> = rows.sortedWith(
        compareBy(
            { when (it.ok) { true -> 0; null -> 1; else -> 2 } },
            {
                when (_state.value.nodeSort) {
                    "snapshot" -> it.poolLatencyMs ?: Int.MAX_VALUE
                    "speed" -> if (it.speedBytesPerSec != null && it.speedBytesPerSec > 0) -(it.speedBytesPerSec / 1024).toInt() else Int.MAX_VALUE
                    "local" -> it.latencyMs ?: Int.MAX_VALUE
                    else -> probeScore(ProbeRank(it.ok, it.latencyMs, it.speedBytesPerSec)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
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
            _state.value.nodes.map { Candidate(it.id, it.url, it.urlTemplate, it.latencyMs, it.capabilities) }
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

    private fun loadProbeCache() {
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

    private fun persistProbeCache() {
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

    fun download() {
        val s = _state.value
        if (s.input.isBlank()) {
            emit("先粘贴一个 GitHub 链接", true)
            return
        }
        val target = try {
            GitHubUrl.parse(s.input)
        } catch (e: Exception) {
            emit("链接解析失败: ${e.message}", true)
            return
        }
        if (target.kind == GitHubUrl.Kind.UNKNOWN) {
            // 不是完整链接就按作者 / 项目名搜，用户不必记 URL 格式
            search(s.input)
            return
        }
        when (target.kind) {
            GitHubUrl.Kind.REPO -> {
                emit("仓库地址没有单个文件，已打开它的文件列表")
                openRepo("${target.owner}/${target.repo}")
            }
            GitHubUrl.Kind.AUTHOR -> {
                emit("作者主页地址，已打开仓库列表")
                openAuthor(target.owner)
            }
            GitHubUrl.Kind.RELEASE_PAGE -> {
                emit("这是 Release 页面，不是文件直链，已打开仓库版本列表，点资产下载")
                openRepo("${target.owner}/${target.repo}")
            }
            else -> {
                val fileName = target.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: "${target.repo}-${target.ref ?: "file"}"
                // 用规范化后的地址：blob 已转 raw，查询串和锚点已去掉
                startDownload(target.original, target, fileName)
            }
        }
    }

    /** 系统分享进来的文本：挑出第一条 GitHub 链接，能识别就直接进入下载/打开仓库。 */
    fun handleSharedText(raw: String) {
        val text = raw.trim()
        if (text.isBlank()) return
        val urls = Regex("https?://\\S+").findAll(text).map { m ->
            m.value.trimEnd('.', ',', '，', '。', ')', ']', '）')
        }.toList()
        val githubUrl = urls.firstOrNull { runCatching { GitHubUrl.parse(it).kind }.getOrNull() != GitHubUrl.Kind.UNKNOWN }
        val candidate = githubUrl ?: urls.firstOrNull() ?: text
        _state.update {
            it.copy(
                input = candidate,
                tab = TAB_HOME,
                authorView = null,
                repoView = null,
                authorOnTop = false,
                settingsOpen = false,
                searchActive = false,
                searchError = null,
            )
        }
        val target = runCatching { GitHubUrl.parse(candidate) }.getOrNull()
        if (target == null || target.kind == GitHubUrl.Kind.UNKNOWN) {
            emit("分享内容里没认出 GitHub 链接，已放进输入框")
            return
        }
        emit("已接收分享链接")
        download()
    }

    /** Release 资产的下载入口；expectedSha256 来自 GitHub 发布的 asset digest，expectedBytes 用于下载前空间预检。 */
    fun downloadAsset(url: String, name: String, expectedSha256: String? = null, expectedBytes: Long? = null) {
        val target = try {
            GitHubUrl.parse(url)
        } catch (e: Exception) {
            emit("链接解析失败", true)
            return
        }
        startDownload(url, target, name.ifBlank { url.substringAfterLast('/') }, expectedSha256, expectedBytes)
    }

    /** 取消当前下载：从队列移除，留半截文件，下次同一链接还能 Range 续传。 */
    fun cancelDownload() {
        cancelRequested = true
        downloadCancelled = true
    }

    /** 暂停当前下载：停连接但把任务留在队列，继续时复用 .part 续传。 */
    fun pauseDownload() {
        if (!_state.value.downloading) return
        pauseRequested = true
        downloadCancelled = true
    }

    fun resumeTask(id: Long) {
        val task = _state.value.downloadQueue.firstOrNull { it.id == id } ?: return
        if (task.status != "paused") return
        if (task.pausedByWifi && _state.value.wifiOnly && !isOnWifi()) {
            emit("当前不是 Wi-Fi，连上后会自动继续", true)
            return
        }
        _state.update { s ->
            s.copy(downloadQueue = s.downloadQueue.map { t ->
                if (t.id == id && t.status == "paused") {
                    t.copy(status = "queued", pausedByWifi = false, error = null)
                } else t
            })
        }
        persistQueue()
        pumpQueue()
    }

    /** 暂停/排队任务直接丢掉并清理 .part，进行中的任务走取消。 */
    fun cancelTask(id: Long) {
        if (activeTaskId == id) {
            cancelDownload()
            return
        }
        val task = _state.value.downloadQueue.firstOrNull { it.id == id }
        if (task != null && task.status == "paused") discardTaskPart(task)
        _state.update { s -> s.copy(downloadQueue = s.downloadQueue.filterNot { it.id == id }) }
        persistQueue()
        if (task?.status == "paused") emit("已移出队列，未完成的片段已清理")
    }

    /** 清掉所有还没开始的暂停/排队任务，不影响正在跑的任务。 */
    fun clearIdleQueue() {
        val idle = _state.value.downloadQueue.filter { it.status != "running" }
        idle.filter { it.status == "paused" }.forEach { discardTaskPart(it) }
        _state.update { s ->
            s.copy(downloadQueue = s.downloadQueue.filter { it.status == "running" })
        }
        persistQueue()
        emit("已清空等待中的任务")
    }

    fun setWifiOnly(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        _state.update { it.copy(wifiOnly = enabled) }
        if (enabled) {
            emit("已开启仅 Wi-Fi 下载：切到移动网络会暂停，连回 Wi-Fi 自动继续")
            handleNetworkChanged()
        } else {
            emit("已关闭仅 Wi-Fi 下载")
            pumpQueue()
        }
    }

    /** 网络变化统一入口：仅 Wi-Fi 下切到移动网络就中断当前任务并标记等待 Wi-Fi，再驱动队列。 */
    private fun handleNetworkChanged() {
        val s = _state.value
        if (s.wifiOnly && activeTaskId != null && !isOnWifi() && !wifiPauseRequested &&
            !pauseRequested && !cancelRequested
        ) {
            wifiPauseRequested = true
            downloadCancelled = true
            emit("已切到移动网络，当前任务暂停，连回 Wi-Fi 后自动继续")
        }
        pumpQueue()
    }

    private fun loadWifiOnly() {
        _state.update { it.copy(wifiOnly = prefs().getBoolean(KEY_WIFI_ONLY, false)) }
    }

    private fun loadConnections() {
        val saved = prefs().getInt(KEY_CONNECTIONS, 4)
        _state.update { it.copy(connections = if (saved in setOf(2, 4, 8)) saved else 4) }
    }

    /** 并发连接数只影响之后新开始的下载，已经跑着的任务不中途改线程数。 */
    fun setConnections(value: Int) {
        if (value !in setOf(2, 4, 8)) return
        prefs().edit().putInt(KEY_CONNECTIONS, value).apply()
        _state.update { it.copy(connections = value) }
        emit("已设为 $value 个并发连接，新任务生效")
    }

    private fun loadProbeLowData() {
        _state.update { it.copy(probeLowData = prefs().getBoolean(KEY_PROBE_LOW_DATA, false)) }
    }

    fun setProbeLowData(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_PROBE_LOW_DATA, enabled).apply()
        _state.update { it.copy(probeLowData = enabled) }
        emit(if (enabled) "已开启省流测速：只测延迟，不下载 512KB 吞吐样本" else "已关闭省流测速：延迟 + 512KB 吞吐")
    }

    private fun isOnWifi(): Boolean {
        val caps = connectivity?.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        val wired = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return wired && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun downloadDir(): File =
        File(getApplication<Application>().getExternalFilesDir(null), "downloads").apply { mkdirs() }

    private fun reservedTargetNames(): Set<String> =
        _state.value.downloadQueue.mapNotNull { it.targetPath?.takeIf { path -> path.isNotBlank() } }
            .map { File(it).name }
            .toSet()

    private fun discardTaskPart(task: DownloadTask) {
        val path = task.targetPath?.takeIf { it.isNotBlank() } ?: return
        val target = File(path)
        if (!target.exists()) DownloadFiles.discardPart(DownloadFiles.partFile(target))
    }

    private fun startDownload(
        link: String,
        target: GitHubUrl,
        fileName: String,
        expectedSha256: String? = null,
        expectedBytes: Long? = null,
    ) {
        val expectedDigest = FileHash.normalizeSha256(expectedSha256)
        val safeTitle = DownloadFiles.sanitize(fileName)
        val existing = _state.value.downloadQueue.firstOrNull { it.url == link }
        if (existing != null) {
            if (existing.status == "paused" && activeTaskId == null) {
                if (existing.pausedByWifi && _state.value.wifiOnly && !isOnWifi()) {
                    emit("这个文件正在等待 Wi-Fi，连上后自动继续", true)
                    return
                }
                emit("这个文件已在队列里暂停，已继续")
                resumeTask(existing.id)
            } else {
                emit(if (existing.status == "running") "这个文件已经在下载了" else "这个文件已经在队列里", true)
            }
            return
        }
        val reserved = reservedTargetNames()
        val targetPath = DownloadFiles.targetFile(downloadDir(), safeTitle, reserved).absolutePath
        val size = expectedBytes?.takeIf { it > 0 }
        val task = DownloadTask(
            id = nextTaskId++,
            url = link,
            title = safeTitle,
            expectedSha256 = expectedDigest,
            status = "queued",
            totalBytes = size,
            expectedBytes = size,
            targetPath = targetPath,
        )
        // 同一链接的旧失败记录在重新排队时清掉，避免修好后还挂一条红字
        val history = _state.value.history.filterNot { !it.ok && it.url == link }
        if (history.size != _state.value.history.size) persistHistory(history)
        _state.update { s ->
            s.copy(
                downloadQueue = s.downloadQueue + task,
                history = history,
            )
        }
        persistQueue()
        pumpQueue()
    }

    /** 下载前看剩余空间够不够已知大小；未知大小返回 null 交给下载过程自己处理。 */
    private fun spaceErrorFor(task: DownloadTask): String? {
        val dir = downloadDir()
        val targetPath = task.targetPath?.takeIf { it.isNotBlank() }
            ?: DownloadFiles.targetFile(dir, task.title, reservedTargetNames()).absolutePath
        val part = DownloadFiles.partFile(File(targetPath))
        val compatible = DownloadFiles.isCompatible(part, task.url, task.expectedSha256)
        val meta = if (compatible) DownloadFiles.readMeta(part) else null
        val need = task.expectedBytes?.takeIf { it > 0 } ?: meta?.totalBytes?.takeIf { it > 0 } ?: return null
        // 多连接 .part 会预分配到完整大小，不能用 part.length() 当已下载量，否则空间检查直接失效
        val have = if (compatible) DownloadFiles.resumableBytes(part) else 0L
        val remain = (need - have).coerceAtLeast(0L)
        if (remain <= 0) return null
        val available = runCatching { StatFs(dir.path).availableBytes }.getOrNull() ?: return null
        if (available >= remain) return null
        val app = getApplication<Application>()
        val needText = Formatter.formatShortFileSize(app, need)
        val leftText = Formatter.formatShortFileSize(app, available)
        return "存储空间不足：需要约 $needText，剩余 $leftText。清理空间后重试"
    }

    private fun pumpQueue() {
        if (queueRunning) return
        val s = _state.value
        if (s.wifiOnly && !isOnWifi()) {
            val waiting = s.downloadQueue.any { it.status == "queued" || (it.status == "paused" && it.pausedByWifi) }
            if (waiting) {
                if (!s.wifiWaiting) {
                    _state.update { it.copy(wifiWaiting = true, downloading = false, speedBytes = 0, activeNodeId = null) }
                    emit("仅 Wi-Fi 下载已开启，当前不是 Wi-Fi/以太网，任务等待网络")
                }
            } else if (s.wifiWaiting) {
                _state.update { it.copy(wifiWaiting = false) }
            }
            return
        }
        if (s.wifiWaiting) _state.update { it.copy(wifiWaiting = false) }
        // 回到 Wi-Fi（或关掉仅 Wi-Fi）：把因切网暂停的任务自动放回队列续传
        val resumed = _state.value.downloadQueue.count { it.status == "paused" && it.pausedByWifi }
        if (resumed > 0) {
            _state.update { st ->
                st.copy(downloadQueue = st.downloadQueue.map { t ->
                    if (t.status == "paused" && t.pausedByWifi) {
                        t.copy(status = "queued", pausedByWifi = false, error = null)
                    } else t
                })
            }
            persistQueue()
            emit("已回到 Wi-Fi，$resumed 个等待中的任务自动继续")
        }
        var next = _state.value.downloadQueue.firstOrNull { it.status == "queued" }
        while (next != null) {
            val spaceError = spaceErrorFor(next)
            if (spaceError == null) break
            val failed = next
            recordFailedDownload(failed.url, failed.title, 0L, spaceError, failed.expectedSha256)
            removeTask(failed.id)
            emit("下载失败：$spaceError", true)
            next = _state.value.downloadQueue.firstOrNull { it.status == "queued" }
        }
        if (next == null) {
            if (_state.value.downloading) _state.update { it.copy(downloading = false, speedBytes = 0) }
            return
        }
        queueRunning = true
        runTask(next)
    }

    private fun runTask(task: DownloadTask) {
        activeTaskId = task.id
        pauseRequested = false
        cancelRequested = false
        wifiPauseRequested = false
        downloadCancelled = false
        viewModelScope.launch {
            val app = getApplication<Application>()
            val outDir = downloadDir()
            val finalFile = task.targetPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                ?: DownloadFiles.targetFile(outDir, task.title, reservedTargetNames())
            val partFile = DownloadFiles.partFile(finalFile)
            val compatible = DownloadFiles.isCompatible(partFile, task.url, task.expectedSha256)
            val resumeBytes = if (compatible) DownloadFiles.resumableBytes(partFile) else 0L
            val resumedTotal = if (compatible) DownloadFiles.readMeta(partFile)?.totalBytes else null
            val startTotal = task.expectedBytes ?: resumedTotal ?: task.totalBytes
            patchTask(task.id) {
                it.copy(
                    status = "running",
                    progressBytes = resumeBytes,
                    totalBytes = startTotal,
                    speedBytes = 0,
                    nodeId = null,
                    error = null,
                    targetPath = finalFile.absolutePath,
                )
            }
            _state.update {
                it.copy(
                    downloading = true,
                    activeTaskId = task.id,
                    activeNodeId = null,
                    downloadName = task.title,
                    progressBytes = resumeBytes,
                    totalBytes = startTotal,
                    speedBytes = 0,
                )
            }
            runCatching { DownloadKeepAliveService.start(app, task.title) }
            try {
                val target = GitHubUrl.parse(task.url)

                // 300ms 一档算速度，太密会刷爆界面，太稀看着像卡住
                var windowAt = System.nanoTime()
                var windowBytes = resumeBytes
                var lastNotifyAt = 0L
                val result = withContext(Dispatchers.IO) {
                    Downloader.download(
                        target, candidatesFor(target), partFile,
                        expectedSha256 = task.expectedSha256,
                        connections = _state.value.connections,
                        directUrl = target.original,
                        sourceUrl = task.url,
                        onProgress = { bytes, total ->
                            val now = System.nanoTime()
                            val elapsedMs = (now - windowAt) / 1_000_000
                            if (elapsedMs >= 300) {
                                val speed = ((bytes - windowBytes).coerceAtLeast(0L)) * 1000 / elapsedMs
                                windowAt = now
                                windowBytes = bytes
                                val prevTotal = _state.value.totalBytes
                                patchTask(task.id, persist = false) {
                                    it.copy(
                                        progressBytes = bytes,
                                        totalBytes = total ?: prevTotal,
                                        speedBytes = speed,
                                    )
                                }
                                _state.update {
                                    it.copy(
                                        progressBytes = bytes,
                                        totalBytes = total ?: it.totalBytes,
                                        speedBytes = speed,
                                    )
                                }
                                val nowMs = System.currentTimeMillis()
                                if (nowMs - lastNotifyAt >= 500) {
                                    lastNotifyAt = nowMs
                                    DownloadKeepAliveService.update(
                                        app, task.title, bytes, total ?: _state.value.totalBytes,
                                    )
                                }
                            }
                        },
                        onNodeStart = { nodeId ->
                            patchTask(task.id, persist = false) { it.copy(nodeId = nodeId) }
                            _state.update { it.copy(activeNodeId = nodeId) }
                        },
                        shouldCancel = { downloadCancelled },
                    )
                }
                when {
                    pauseRequested && !cancelRequested -> {
                        val kept = DownloadFiles.resumableBytes(partFile)
                        val resumed = result.resumable || kept > 0L
                        val shownBytes = maxOf(result.bytes, kept)
                        patchTask(task.id) {
                            it.copy(
                                status = "paused",
                                pausedByWifi = false,
                                progressBytes = shownBytes,
                                speedBytes = 0,
                                nodeId = null,
                                error = if (resumed) null else "没有留下可续传的数据，继续时会重新开始",
                            )
                        }
                        _state.update {
                            it.copy(
                                progressBytes = if (_state.value.activeTaskId == task.id) shownBytes else it.progressBytes,
                                speedBytes = 0,
                            )
                        }
                        emit(if (resumed) "已暂停，已下的部分留着，继续时续传" else "已暂停，没有可续传的数据，继续时重新开始")
                    }
                    cancelRequested -> {
                        removeTask(task.id)
                        emit(if (result.resumable) "已取消，已下的部分留着，下次续传" else "已取消，没有留下可续传的数据，下次重新开始")
                    }
                    wifiPauseRequested && !result.ok -> {
                        val kept = DownloadFiles.resumableBytes(partFile)
                        val resumed = result.resumable || kept > 0L
                        patchTask(task.id) {
                            it.copy(
                                status = "paused",
                                pausedByWifi = true,
                                progressBytes = maxOf(result.bytes, kept),
                                speedBytes = 0,
                                nodeId = null,
                                error = if (resumed) "已切到移动网络，等待 Wi-Fi 后自动继续"
                                else "已切到移动网络，等待 Wi-Fi 后自动继续（将重新开始）",
                            )
                        }
                        emit("当前任务已暂停，标记「等待 Wi-Fi」；连回 Wi-Fi 后自动继续")
                    }
                    result.cancelled -> {
                        removeTask(task.id)
                        emit(if (result.resumable) "已取消，已下的部分留着，下次续传" else "已取消，没有留下可续传的数据，下次重新开始")
                    }
                    result.ok && DownloadFiles.finish(result.file, finalFile) -> {
                        addHistory(
                            HistoryRow(
                                title = finalFile.name,
                                url = task.url,
                                file = finalFile.absolutePath,
                                bytes = finalFile.length(),
                                nodeId = result.nodeId,
                                at = System.currentTimeMillis(),
                                sha256 = result.sha256,
                                expectedSha256 = task.expectedSha256,
                                route = result.errors,
                            )
                        )
                        removeTask(task.id)
                        refreshFiles()
                        // 下载完直接落到文件管理页，文件就在眼前，不会"下了找不到"
                        _state.update {
                            it.copy(
                                downloading = false,
                                progressBytes = result.bytes,
                                totalBytes = result.bytes,
                                speedBytes = 0,
                                activeNodeId = null,
                                tab = TAB_DOWNLOADS,
                                authorView = null,
                                repoView = null,
                                authorOnTop = false,
                            )
                        }
                        runCatching {
                            DownloadKeepAliveService.notifyComplete(app, finalFile.name, task.expectedSha256 != null)
                        }
                        emit(
                            if (task.expectedSha256 != null) "下载完成：${finalFile.name}，SHA-256 已核对，已在「文件」页"
                            else "下载完成：${finalFile.name}，已在「文件」页"
                        )
                        maybeAutoExport(finalFile)
                        val update = _state.value.updateInfo
                        if (update != null && update.downloadUrl == task.url) {
                            if (task.expectedSha256 == null) {
                                emit(
                                    "更新包已下载，但缺少 SHA-256 摘要，未拉起安装器；请在「文件」页核对后手动安装",
                                    true,
                                )
                            } else {
                                val opened = FileOpener.installApk(app, finalFile)
                                emit(
                                    if (opened) "更新包已校验，已交给系统安装器"
                                    else "更新包已下载并校验，可在「文件」页点系统安装器打开",
                                    !opened,
                                )
                            }
                        }
                    }
                    result.ok -> {
                        val message = "下载完成但改不了文件名，文件还在 .part 里"
                        recordFailedDownload(task.url, finalFile.name, DownloadFiles.resumableBytes(partFile), message, task.expectedSha256)
                        removeTask(task.id)
                        emit(message, true)
                    }
                    else -> {
                        val message = DownloadFailure.summary(result.errors, result.nodesTried, result.error)
                        recordFailedDownload(task.url, finalFile.name, DownloadFiles.resumableBytes(partFile), message, task.expectedSha256)
                        removeTask(task.id)
                        emit("下载失败：$message", true)
                    }
                }
            } catch (e: CancellationException) {
                if (pauseRequested) patchTask(task.id) { it.copy(status = "paused", speedBytes = 0) }
                else removeTask(task.id)
            } catch (e: Exception) {
                if (wifiPauseRequested && !pauseRequested && !cancelRequested) {
                    val keptBytes = DownloadFiles.resumableBytes(partFile)
                    val hasPart = keptBytes > 0
                    patchTask(task.id) {
                        it.copy(
                            status = "paused",
                            pausedByWifi = true,
                            progressBytes = if (hasPart) keptBytes else it.progressBytes,
                            speedBytes = 0,
                            nodeId = null,
                            error = if (hasPart) "已切到移动网络，等待 Wi-Fi 后自动继续"
                            else "已切到移动网络，等待 Wi-Fi 后自动继续（将重新开始）",
                        )
                    }
                    emit("当前任务已暂停，标记「等待 Wi-Fi」；连回 Wi-Fi 后自动继续")
                } else {
                    val message = DownloadFailure.label(e.message)
                    recordFailedDownload(task.url, DownloadFiles.sanitize(task.title), 0L, message, task.expectedSha256)
                    removeTask(task.id)
                    emit("下载失败：$message", true)
                }
            } finally {
                runCatching { DownloadKeepAliveService.stop(app) }
                activeTaskId = null
                queueRunning = false
                wifiPauseRequested = false
                _state.update { it.copy(downloading = false, speedBytes = 0, activeNodeId = null, activeTaskId = null) }
                pumpQueue()
            }
        }
    }

    private fun patchTask(id: Long, persist: Boolean = true, transform: (DownloadTask) -> DownloadTask) {
        _state.update { s -> s.copy(downloadQueue = s.downloadQueue.map { if (it.id == id) transform(it) else it }) }
        if (persist) persistQueue()
    }

    private fun removeTask(id: Long) {
        _state.update { s -> s.copy(downloadQueue = s.downloadQueue.filterNot { it.id == id }) }
        persistQueue()
    }

    private fun recordFailedDownload(
        link: String,
        title: String,
        bytes: Long,
        message: String,
        expectedSha256: String? = null,
    ) {
        addHistory(
            HistoryRow(
                title = title,
                url = link,
                file = "",
                bytes = bytes.coerceAtLeast(0L),
                nodeId = null,
                at = System.currentTimeMillis(),
                ok = false,
                error = message,
                expectedSha256 = expectedSha256,
            )
        )
    }

    /** 失败记录点重试：直接重新排队，不打断当前任务。 */
    fun retryDownload(row: HistoryRow) {
        val expected = FileHash.normalizeSha256(row.expectedSha256)
        val target = runCatching { GitHubUrl.parse(row.url) }.getOrNull()
        if (target != null && target.kind !in listOf(
                GitHubUrl.Kind.REPO, GitHubUrl.Kind.AUTHOR, GitHubUrl.Kind.UNKNOWN, GitHubUrl.Kind.RELEASE_PAGE
            )
        ) {
            startDownload(row.url, target, row.title.ifBlank { row.url.substringAfterLast('/') }, expected)
        } else {
            _state.update {
                it.copy(
                    input = row.url,
                    tab = TAB_HOME,
                    authorView = null,
                    repoView = null,
                    authorOnTop = false,
                )
            }
            download()
        }
    }

    /** 一条龙重试所有失败记录，统一进下载队列。 */
    fun retryAllFailed() {
        val failed = _state.value.history.filter { !it.ok }
        if (failed.isEmpty()) return
        var queued = 0
        val queuedUrls = mutableSetOf<String>()
        for (row in failed) {
            val target = runCatching { GitHubUrl.parse(row.url) }.getOrNull() ?: continue
            if (target.kind in listOf(
                    GitHubUrl.Kind.REPO, GitHubUrl.Kind.AUTHOR, GitHubUrl.Kind.UNKNOWN, GitHubUrl.Kind.RELEASE_PAGE
                )
            ) continue
            val expected = FileHash.normalizeSha256(row.expectedSha256)
            val existing = _state.value.downloadQueue.firstOrNull { it.url == row.url && it.status != "done" }
            if (existing != null) {
                if (existing.status == "paused") {
                    resumeTask(existing.id)
                    queuedUrls += row.url
                    queued++
                }
                continue
            }
            val title = DownloadFiles.sanitize(row.title.ifBlank { row.url.substringAfterLast('/') })
            val targetPath = DownloadFiles.targetFile(downloadDir(), title, reservedTargetNames()).absolutePath
            val task = DownloadTask(
                id = nextTaskId++,
                url = row.url,
                title = title,
                expectedSha256 = expected,
                status = "queued",
                targetPath = targetPath,
            )
            _state.update { s -> s.copy(downloadQueue = s.downloadQueue + task) }
            queuedUrls += row.url
            queued++
        }
        if (queued == 0) {
            emit("失败记录都已在队列里，没有新增任务", true)
            return
        }
        persistQueue()
        val history = _state.value.history.filterNot { !it.ok && it.url in queuedUrls }
        persistHistory(history)
        _state.update { it.copy(history = history) }
        emit("已把 $queued 个失败任务重新排队")
        pumpQueue()
    }

    fun clearFailedHistory() {
        val rows = _state.value.history.filter { it.ok }
        persistHistory(rows)
        _state.update { it.copy(history = rows) }
        emit("已清空失败记录")
        if (_state.value.settingsOpen) refreshDataStats()
    }

    fun openSettings() {
        _state.update { it.copy(settingsOpen = true, settingsTab = "about", lastMessage = null, error = null) }
        refreshUpdateStatus()
        refreshDataStats()
    }

    fun openSettingsAbout() {
        _state.update { it.copy(settingsOpen = true, settingsTab = "about", lastMessage = null, error = null) }
        refreshUpdateStatus()
        refreshDataStats()
    }

    private fun refreshUpdateStatus() {
        val status = AppUpdateCenter.status(getApplication())
        _state.update {
            it.copy(
                updateLastCheckedAt = status.checkedAt,
                updateLastAttemptAt = status.attemptedAt,
                updateLastResult = status.result,
                updateLastError = status.error,
            )
        }
    }

    fun openFeedback() {
        _state.update { it.copy(settingsOpen = true, settingsTab = "feedback", lastMessage = null, error = null) }
        loadFeedbackConfig()
    }

    fun closeSettings() {
        _state.update { it.copy(settingsOpen = false, feedbackPendingSubmit = false) }
    }

    fun setSettingsTab(tab: String) {
        val normalized = when (tab) {
            "data" -> "data"
            "feedback" -> "feedback"
            else -> "about"
        }
        _state.update { it.copy(settingsTab = normalized) }
        if (normalized == "feedback") loadFeedbackConfig()
        if (normalized == "about") refreshUpdateStatus()
    }

    /** 远端 feedback.json 决定匿名中继地址；先尝试镜像并发拉取，失败就退回安装包内占位配置。 */
    fun loadFeedbackConfig(force: Boolean = false) {
        val current = _state.value
        if (current.feedbackConfigLoading || (current.feedbackConfigLoaded && !force)) return
        _state.update { it.copy(feedbackConfigLoading = true) }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val remote = withContext(Dispatchers.IO) {
                runCatching { FeedbackConfigFetcher.fetch(mirrorCandidates) }.getOrNull()
            }
            val local = withContext(Dispatchers.IO) {
                val text = runCatching { app.assets.open("feedback.json").bufferedReader().use { it.readText() } }.getOrNull()
                Feedback.parseConfig(text)
            }
            val urls = remote?.relayUrls ?: local?.relayUrls ?: emptyList()
            val pending = _state.value.feedbackPendingSubmit
            _state.update {
                it.copy(
                    feedbackRelayUrls = urls,
                    feedbackConfigLoaded = true,
                    feedbackConfigLoading = false,
                    feedbackPendingSubmit = false,
                )
            }
            if (pending) {
                val draft = feedbackDraft()
                val invalid = Feedback.validate(draft)
                if (invalid != null) {
                    _state.update { it.copy(feedbackError = invalid, feedbackSubmitted = false) }
                } else if (urls.isNotEmpty()) {
                    submitFeedbackToRelays(draft, urls)
                } else {
                    _state.update {
                        it.copy(
                            feedbackError = "匿名提交通道尚未配置；可以复制内容、用系统分享，或打开 GitHub 提交",
                            feedbackSubmitted = false,
                        )
                    }
                }
            }
        }
    }

    fun onFeedbackKindChange(kind: String) {
        if (kind != Feedback.KIND_BUG && kind != Feedback.KIND_NODE) return
        _state.update { it.copy(feedbackKind = kind, feedbackError = null, feedbackSubmitted = false, feedbackResultUrl = null) }
    }

    fun onFeedbackTitleChange(value: String) { _state.update { it.copy(feedbackTitle = value.take(Feedback.MAX_TITLE), feedbackError = null) } }
    fun onFeedbackContentChange(value: String) { _state.update { it.copy(feedbackContent = value.take(Feedback.MAX_CONTENT), feedbackError = null) } }
    fun onFeedbackNodeUrlChange(value: String) { _state.update { it.copy(feedbackNodeUrl = value.take(Feedback.MAX_NODE_URL + 20), feedbackError = null) } }
    fun onFeedbackContactChange(value: String) { _state.update { it.copy(feedbackContact = value.take(Feedback.MAX_CONTACT), feedbackError = null) } }

    fun feedbackDraft(): FeedbackDraft {
        val s = _state.value
        return FeedbackDraft(
            kind = s.feedbackKind,
            title = s.feedbackTitle,
            content = s.feedbackContent,
            nodeUrl = s.feedbackNodeUrl,
            contact = s.feedbackContact,
            appVersion = s.appVersion,
            appVersionCode = s.appVersionCode,
            androidApi = s.androidApi,
            abis = s.deviceAbis.joinToString("/"),
        )
    }

    fun feedbackShareText(): String {
        val draft = feedbackDraft()
        return "${Feedback.effectiveTitle(draft)}\n\n${Feedback.buildBody(draft)}"
    }

    fun feedbackIssueUrl(): String = Feedback.githubIssueUrl(feedbackDraft())

    fun submitFeedback() {
        val s = _state.value
        if (s.feedbackSending) return
        val draft = feedbackDraft()
        val invalid = Feedback.validate(draft)
        if (invalid != null) {
            _state.update { it.copy(feedbackError = invalid, feedbackSubmitted = false) }
            return
        }
        if (s.feedbackRelayUrls.isNotEmpty()) {
            submitFeedbackToRelays(draft, s.feedbackRelayUrls)
            return
        }
        // 配置还在加载就等它完成再续交；已加载但为空时只强制刷新一次，不立刻误报未配置
        _state.update { it.copy(feedbackPendingSubmit = true, feedbackError = null, feedbackSubmitted = false) }
        if (!s.feedbackConfigLoading) loadFeedbackConfig(force = true)
    }

    private fun submitFeedbackToRelays(draft: FeedbackDraft, urls: List<String>) {
        _state.update {
            it.copy(
                feedbackSending = true,
                feedbackPendingSubmit = false,
                feedbackError = null,
                feedbackSubmitted = false,
                feedbackResultUrl = null,
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                var last = Feedback.SubmitResult(false, error = "匿名提交失败，请稍后再试")
                for (url in urls) {
                    val r = Feedback.submit(url, draft)
                    if (r.ok) return@withContext r
                    last = r
                }
                last
            }
            if (result.ok) {
                _state.update {
                    it.copy(
                        feedbackSending = false,
                        feedbackSubmitted = true,
                        feedbackResultUrl = result.issueUrl,
                        feedbackError = null,
                    )
                }
                emit("反馈已匿名提交")
            } else {
                _state.update {
                    it.copy(
                        feedbackSending = false,
                        feedbackSubmitted = false,
                        feedbackError = result.error ?: "匿名提交失败，请稍后再试",
                    )
                }
            }
        }
    }

    fun resetFeedbackForm() {
        _state.update {
            it.copy(
                feedbackKind = Feedback.KIND_BUG,
                feedbackTitle = "",
                feedbackContent = "",
                feedbackNodeUrl = "",
                feedbackContact = "",
                feedbackPendingSubmit = false,
                feedbackError = null,
                feedbackSubmitted = false,
                feedbackResultUrl = null,
            )
        }
    }

    /** 重算本机占用并刷新诊断摘要；内容都在本机拼，不写日志也不上传。 */
    fun refreshDataStats() {
        val onWifi = runCatching { isOnWifi() }.getOrNull()
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) { computeDataStats() }
            val latest = _state.value
            val queue = latest.downloadQueue
            val totalBytes = queue.mapNotNull { it.totalBytes }.takeIf { it.isNotEmpty() }?.let { list -> list.sumOf { it } }
            val rs = latest.refreshStatus
            val summary = Diagnostics.build(
                Diagnostics.Input(
                    appVersion = latest.appVersion,
                    versionCode = latest.appVersionCode,
                    androidApi = latest.androidApi,
                    abis = latest.deviceAbis,
                    nodesTotal = latest.nodes.size.takeIf { it > 0 } ?: latest.poolTotal,
                    nodesOnline = latest.nodes.count { it.ok == true },
                    nodesFailed = latest.nodes.count { it.ok == false },
                    nodesMeasured = latest.nodes.count { it.measuredAt != null },
                    snapshotUpdatedAt = latest.dataUpdatedAt,
                    refreshRegistered = rs.registered,
                    refreshError = rs.error,
                    refreshLastResult = rs.lastResult,
                    refreshNextAt = rs.nextAt,
                    wifiOnly = latest.wifiOnly,
                    wifiWaiting = latest.wifiWaiting,
                    onWifi = onWifi,
                    queueRunning = queue.count { it.status == "running" },
                    queueQueued = queue.count { it.status == "queued" },
                    queuePaused = queue.count { it.status == "paused" },
                    queueWifiPaused = queue.count { it.status == "paused" && it.pausedByWifi },
                    queueDownloadedBytes = queue.sumOf { it.progressBytes },
                    queueTotalBytes = totalBytes,
                    completedCount = latest.history.count { it.ok },
                    failedCount = latest.history.count { !it.ok },
                    recentFailures = latest.history.filter { !it.ok }.take(3)
                        .map { "${it.title}：${it.error ?: "未知原因"}" },
                    translationCount = stats.translationCount,
                    translationBytes = stats.translationBytes,
                    probeCount = stats.probeCount,
                    probeBytes = stats.probeBytes,
                    recentSearchCount = stats.searchCount,
                    recentSearchBytes = stats.searchBytes,
                    downloadFileCount = stats.downloadFiles,
                    downloadBytes = stats.downloadBytes,
                    orphanPartCount = stats.orphanParts,
                    orphanPartBytes = stats.orphanBytes,
                    tokenSaved = latest.tokenSaved,
                    exportDirSet = !latest.exportDirName.isNullOrBlank(),
                )
            )
            _state.update { it.copy(dataStats = stats, diagnosticsText = summary) }
        }
    }

    private fun computeDataStats(): DataStats {
        val state = _state.value
        val dir = downloadDir()
        val targets = state.downloadQueue.mapNotNull { t ->
            t.targetPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        }
        val orphans = DownloadFiles.orphanSidecars(dir, targets)
        val doneFiles = dir.listFiles()?.filter { it.isFile && !DownloadFiles.isSidecarName(it.name) }.orEmpty()
        val failed = state.history.filter { !it.ok }
        val p = prefs()
        fun storedBytes(key: String): Long = p.getString(key, null)?.toByteArray()?.size?.toLong() ?: 0L
        return DataStats(
            downloadFiles = doneFiles.size,
            downloadBytes = doneFiles.sumOf { it.length() },
            orphanParts = orphans.size,
            orphanBytes = orphans.sumOf { it.length() },
            translationCount = state.translations.size,
            translationBytes = storedBytes(KEY_TRANSLATIONS),
            probeCount = probeCache.size,
            probeBytes = storedBytes(KEY_PROBE_CACHE),
            searchCount = state.recentSearches.size,
            searchBytes = storedBytes(KEY_RECENT_SEARCH),
            failedCount = failed.size,
            failedBytes = historyJson(failed).toByteArray().size.toLong(),
        )
    }

    fun clearTranslationCache() {
        if (_state.value.translating.isNotEmpty()) {
            emit("有翻译请求进行中，稍后再清理", true)
            return
        }
        prefs().edit().remove(KEY_TRANSLATIONS).apply()
        _state.update { it.copy(translations = emptyMap(), translateErrors = emptyMap()) }
        emit("翻译缓存已清理")
        if (_state.value.settingsOpen) refreshDataStats()
    }

    fun clearProbeCache() {
        if (_state.value.probing) {
            emit("正在测速，完成后再清理", true)
            return
        }
        probeCache = emptyMap()
        prefs().edit().remove(KEY_PROBE_CACHE).apply()
        _state.update { st ->
            st.copy(
                nodes = st.nodes.map {
                    it.copy(
                        latencyMs = null,
                        ok = null,
                        error = null,
                        speedBytesPerSec = null,
                        measuredAt = null,
                        speedError = null,
                    )
                },
                lastProbeAt = null,
            )
        }
        emit("测速缓存已清理")
        if (_state.value.settingsOpen) refreshDataStats()
    }

    fun clearRecentSearches() {
        prefs().edit().remove(KEY_RECENT_SEARCH).apply()
        _state.update { it.copy(recentSearches = emptyList()) }
        emit("最近搜索已清理")
        if (_state.value.settingsOpen) refreshDataStats()
    }

    /** 只删下载目录里没被当前队列引用的 .part/.meta/.meta.tmp，已完成文件与队列片段不动。 */
    fun cleanOrphanParts() {
        viewModelScope.launch {
            val dir = downloadDir()
            val targets = _state.value.downloadQueue.mapNotNull { t ->
                t.targetPath?.takeIf { it.isNotBlank() }?.let { File(it) }
            }
            val candidates = withContext(Dispatchers.IO) {
                DownloadFiles.orphanSidecars(dir, targets).map { it.name }
            }
            // 回到主线程后按当前队列再核一遍引用并同步删除，避免与刚入队的同目标任务抢 .part
            val protectedNames = _state.value.downloadQueue.mapNotNull { t ->
                t.targetPath?.takeIf { it.isNotBlank() }?.let { File(it) }
            }.flatMap { DownloadFiles.sidecarNames(it) }.toSet()
            var count = 0
            var bytes = 0L
            candidates.filterNot { it in protectedNames }.forEach { name ->
                val f = File(dir, name)
                if (f.isFile) {
                    val len = f.length()
                    if (f.delete()) {
                        count++
                        bytes += len
                    }
                }
            }
            emit(
                if (count > 0) "已清理 $count 个孤立片段，释放 ${Diagnostics.formatBytes(bytes)}"
                else "没有需要清理的孤立片段"
            )
            if (_state.value.settingsOpen) refreshDataStats()
        }
    }

    fun openFile(path: String) {
        val file = File(path)
        if (!file.exists()) {
            emit("文件不在了，可能被清理掉了")
            refreshFiles()
            return
        }
        val ok = FileOpener.open(getApplication(), file)
        if (!ok) emit("没有能打开这种文件的应用，可以试试分享")
    }

    fun shareFile(path: String) {
        val file = File(path)
        if (!file.exists()) {
            emit("文件不在了，可能被清理掉了")
            refreshFiles()
            return
        }
        if (!FileOpener.share(getApplication(), file)) emit("分享失败")
    }

    fun deleteFile(path: String) {
        val f = File(path)
        val ok = !f.exists() || f.delete()
        if (ok) {
            // 文件都没了，首页「最近」别还挂着一条点开就报不存在的记录
            val rows = _state.value.history.filterNot { it.ok && it.file == f.absolutePath }
            persistHistory(rows)
            removeExportFailure(f.absolutePath)
            _state.update { it.copy(history = rows) }
        }
        refreshFiles()
        emit(if (ok) "已删除 ${f.name}" else "删不掉这个文件")
    }

    /** 文件页多选删除：逐项删除并清理历史/失败导出记录，最后统一刷新一次列表。 */
    fun deleteFiles(paths: Collection<String>) {
        val targets = paths.map { File(it) }.filter { it.exists() }
        if (targets.isEmpty()) return
        var removed = 0
        var bytes = 0L
        val removedPaths = mutableSetOf<String>()
        for (f in targets) {
            val size = f.length()
            if (f.delete()) {
                removed++
                bytes += size
                removedPaths += f.absolutePath
                removeExportFailure(f.absolutePath)
            }
        }
        if (removedPaths.isNotEmpty()) {
            val rows = _state.value.history.filterNot { it.ok && it.file in removedPaths }
            persistHistory(rows)
            _state.update { it.copy(history = rows) }
        }
        refreshFiles()
        emit(if (removed > 0) "已删除 $removed 个文件，释放 ${Diagnostics.formatBytes(bytes)}" else "选中的文件删不掉", removed == 0)
    }

    fun setFileFilter(category: String?) {
        _state.update { it.copy(fileFilter = category) }
    }

    fun setFileQuery(value: String) {
        _state.update { it.copy(fileQuery = value) }
    }

    fun setFileSort(sort: String) {
        _state.update { it.copy(fileSort = sort) }
    }

    /** 文件对应的来源链接（从下载记录里找），外部工具衔接用。 */
    fun sourceUrlOf(path: String): String? =
        _state.value.history.firstOrNull { it.ok && it.file == path }?.url

    fun canOpenInObtainium(path: String): Boolean {
        val url = sourceUrlOf(path) ?: return false
        return FileOpener.obtainiumIntent(getApplication(), url) != null
    }

    fun canOpenInAppManager(path: String): Boolean {
        val file = File(path)
        return FileOpener.appManagerIntent(getApplication(), file) != null
    }

    fun openInObtainium(path: String) {
        val url = sourceUrlOf(path)
        if (url.isNullOrBlank()) {
            emit("没有找到这个文件的 GitHub 来源，无法交给 Obtainium", true)
            return
        }
        if (!FileOpener.openObtainium(getApplication(), url)) {
            emit("没有检测到可接收链接的 Obtainium", true)
        }
    }

    fun openInAppManager(path: String) {
        val file = File(path)
        if (!FileOpener.openAppManager(getApplication(), file)) {
            emit("没有检测到可检查 APK 的 AppManager，或系统不允许外部应用打开", true)
        }
    }

    fun installWithSystem(path: String) {
        val file = File(path)
        if (!FileOpener.installApk(getApplication(), file)) {
            emit("没有可用的系统安装器，或文件不是 APK", true)
        }
    }

    /** 扫下载目录出真实文件列表，下载管理页的数据来源。 */
    fun refreshFiles() {
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                val dir = File(getApplication<Application>().getExternalFilesDir(null), "downloads")
                (dir.listFiles() ?: emptyArray())
                    .filter { it.isFile && !DownloadFiles.isSidecarName(it.name) }
                    .sortedByDescending { it.lastModified() }
                    .map {
                        FileRow(
                            it.name, it.absolutePath, it.length(), it.lastModified(),
                            FileCategory.of(it.name),
                            // 目录本身也可能读不到，路径拿不到就空着，界面不显示这一行
                            runCatching {
                                it.absolutePath
                                    .substringAfter(getApplication<Application>().packageName + "/")
                                    .removePrefix("files/")
                            }.getOrDefault(""),
                        )
                    }
            }
            _state.update { it.copy(files = rows) }
        }
    }

    fun openAuthor(name: String) {
        // 入口可能是仓库页的作者链接；保留 repoView 在下面，返回时能回到仓库页
        _state.update {
            it.copy(
                authorView = AuthorView(name = name, loading = true),
                authorOnTop = true,
            )
        }
        viewModelScope.launch {
            val (profile, page) = withContext(Dispatchers.IO) {
                coroutineScope {
                    val profileD = async { GitHubApi.userProfile(name, endpoints, token()) }
                    val reposD = async { GitHubApi.ownerReposPaged(name, endpoints, token()) }
                    profileD.await() to reposD.await()
                }
            }
            val error = if (page == null) {
                "没拉到仓库列表；如果设置了 token，请求只直连 api.github.com，直连失败可到「收藏」页清除 token 改走镜像节点"
            } else null
            _state.update { s ->
                val current = s.authorView
                if (current == null || current.name != name) s else s.copy(
                    authorView = AuthorView(
                        name = name,
                        loading = false,
                        profile = profile,
                        repos = (page?.items ?: emptyList()).filter { it.isPublic },
                        error = error,
                        truncated = page?.truncated ?: false,
                    )
                )
            }
        }
    }

    fun closeAuthor() {
        _state.update { it.copy(authorView = null, authorOnTop = false) }
    }

    fun setAuthorKind(kind: String) {
        _state.update { it.copy(authorKind = kind) }
    }

    /** 项目仓库页：拉仓库信息、Release（带资产）和 tag，合成一张完整版本表。 */
    fun openRepo(fullName: String) {
        _state.update {
            it.copy(
                repoView = RepoView(fullName = fullName, loading = true),
                authorOnTop = false,
                repoQuery = "",
                repoKind = VersionFilter.ALL,
                repoAssetPlatform = null,
            )
        }
        viewModelScope.launch {
            val parts = fullName.split('/', limit = 2)
            if (parts.size < 2) {
                _state.update { it.copy(repoView = RepoView(fullName, false, error = "项目名要写成 owner/repo")) }
                return@launch
            }
            val (owner, repo) = parts
            // 先确认可见性：私有仓库不请求 Release/tag，不展示简介和文件
            val info = withContext(Dispatchers.IO) { GitHubApi.repoInfo(owner, repo, endpoints, token()) }
            if (info != null && !info.isPublic) {
                if (isFavorited("repo:$fullName")) {
                    val list = _state.value.favorites.filterNot { it.key == "repo:$fullName" }
                    saveFavorites(list)
                    _state.update { it.copy(favorites = list) }
                }
                _state.update { s ->
                    if (s.repoView?.fullName != fullName) s else s.copy(
                        repoView = RepoView(fullName, false, privateBlocked = true)
                    )
                }
                return@launch
            }
            val data = withContext(Dispatchers.IO) {
                // 公开仓库：Release 和 tag 两路并发，省一次往返
                coroutineScope {
                    val relD = async { GitHubApi.releases(owner, repo, endpoints, token()) }
                    val tagD = async { GitHubApi.tagsDetailed(owner, repo, endpoints, token()) }
                    val readmeD = async { runCatching { GitHubApi.readme(owner, repo, endpoints, token()) }.getOrNull() }
                    val rels = relD.await()
                    val tgs = tagD.await()
                    val readme = readmeD.await()
                    val versions = GitHubApi.versionEntries(owner, repo, rels.items, tgs.items.map { it.name })
                    LoadedRepo(info, versions, rels.truncated || tgs.truncated, tgs.items, readme)
                }
            }
            val versions = data.versions
            val truncated = data.truncated
            val err = if (versions.isEmpty()) {
                "没拉到 Release 和 tag。可能项目没发布过，也可能接口请求失败；如果设置了 token，请求只直连 api.github.com，直连失败可到「收藏」页清除 token 改走镜像节点"
            } else null
            _state.update { s ->
                if (s.repoView?.fullName != fullName) s else s.copy(
                    repoView = RepoView(fullName, false, info, versions, truncated, err, readme = data.readme)
                )
            }
            fillTagDates(fullName, owner, repo, data.tagRefs)
        }
    }

    /**
     * tag-only 的版本没有发布时间。优先用 tag 的 commit sha 去最近提交里批量对日期，
     * 覆盖到第 20 个之后的 tag；对不上的少量旧 tag 再走单条查询兜底，连续 4 个查不到就停。
     */
    private suspend fun fillTagDates(
        fullName: String,
        owner: String,
        repo: String,
        refs: List<GitHubApi.TagRef>,
    ) {
        val pending = _state.value.repoView
            ?.takeIf { it.fullName == fullName }
            ?.versions
            ?.filter { !it.fromRelease && it.publishedAt == null }
            ?: return
        if (pending.isEmpty()) return
        val dates = mutableMapOf<String, String>()
        val unresolved = mutableListOf<GitHubApi.VersionEntry>()
        for (v in pending) {
            val cached = tagDateCache["$fullName@${v.tag}"]
            if (cached != null) dates[v.tag] = cached else unresolved += v
        }
        if (unresolved.isEmpty()) {
            applyTagDates(fullName, dates)
            return
        }

        val commits = withContext(Dispatchers.IO) {
            runCatching { GitHubApi.recentCommitDates(owner, repo, endpoints, token()) }.getOrNull() ?: emptyMap()
        }
        val matched = GitHubApi.matchTagDates(refs, commits)
        for (v in unresolved) {
            val date = matched[v.tag] ?: continue
            tagDateCache["$fullName@${v.tag}"] = date
            dates[v.tag] = date
        }
        if (dates.isNotEmpty()) applyTagDates(fullName, dates)

        var misses = 0
        var lookups = 0
        for (v in unresolved) {
            if (v.tag in dates) continue
            if (lookups >= TAG_DATE_FALLBACK_LIMIT || misses >= 4) break
            lookups++
            val date = withContext(Dispatchers.IO) {
                GitHubApi.tagDate(owner, repo, v.tag, endpoints.take(2), token())
            }
            if (date != null) {
                tagDateCache["$fullName@${v.tag}"] = date
                dates[v.tag] = date
                misses = 0
            } else {
                misses++
            }
        }
        if (lookups > 0) applyTagDates(fullName, dates)
    }

    private fun applyTagDates(fullName: String, dates: Map<String, String>) {
        if (dates.isEmpty()) return
        _state.update { s ->
            val view = s.repoView?.takeIf { it.fullName == fullName } ?: return@update s
            s.copy(repoView = view.copy(versions = GitHubApi.withTagDates(view.versions, dates)))
        }
    }

    fun onRepoQueryChange(value: String) {
        _state.update { it.copy(repoQuery = value) }
    }

    fun setRepoKind(kind: String) {
        _state.update { it.copy(repoKind = kind) }
    }

    fun setRepoAssetPlatform(platform: String?) {
        _state.update { it.copy(repoAssetPlatform = platform) }
    }

    fun retryRepo() {
        _state.value.repoView?.fullName?.let { openRepo(it) }
    }

    fun closeRepo() {
        _state.update { it.copy(repoView = null, authorOnTop = false) }
    }

    /** 翻译用户点开的公开英文文本；结果落盘缓存，下次打开不重复发请求 */
    fun translate(text: String) {
        val key = text.trim()
        if (key.isEmpty()) return
        val s = _state.value
        if (s.translations.containsKey(key) || key in s.translating) return
        _state.update {
            it.copy(
                translating = it.translating + key,
                translateErrors = it.translateErrors - key,
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Translator.translateToZh(key) }.getOrNull()
            }
            if (result.isNullOrBlank()) {
                _state.update { state ->
                    state.copy(
                        translating = state.translating - key,
                        translateErrors = state.translateErrors + (key to "在线翻译没返回结果（服务限流或网络不通），可重试、复制原文或用其他应用翻译"),
                    )
                }
            } else {
                var saved: Map<String, String> = emptyMap()
                _state.update { state ->
                    saved = (state.translations + (key to result)).entries
                        .toList()
                        .takeLast(MAX_TRANSLATIONS)
                        .associate { it.key to it.value }
                    state.copy(
                        translating = state.translating - key,
                        translations = saved,
                        translateErrors = state.translateErrors - key,
                    )
                }
                persistTranslationCache(saved)
            }
        }
    }

    private fun loadTranslationCache() {
        val raw = prefs().getString(KEY_TRANSLATIONS, null) ?: return
        val map = runCatching {
            val o = JSONObject(raw)
            buildMap {
                o.keys().forEach { k ->
                    val v = o.optString(k)
                    if (v.isNotBlank()) put(k, v)
                }
            }
        }.getOrNull() ?: return
        if (map.isNotEmpty()) _state.update { it.copy(translations = map) }
    }

    private fun persistTranslationCache(map: Map<String, String>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        prefs().edit().putString(KEY_TRANSLATIONS, o.toString()).apply()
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
    fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            val chooser = Intent.createChooser(send, "用其他应用翻译")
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

    private fun prefs() = getApplication<Application>()
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun loadDownloadQueue() {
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
                    add(
                        DownloadTask(
                            id = id,
                            url = url,
                            title = o.optString("title").ifBlank { DownloadFiles.sanitize(url.substringAfterLast('/')) },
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
        _state.update { it.copy(downloadQueue = restored) }
        persistQueue()
    }

    private fun persistQueue() {
        val arr = JSONArray()
        _state.value.downloadQueue.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("url", t.url)
                put("title", t.title)
                put("expectedSha256", t.expectedSha256 ?: "")
                put("expectedBytes", t.expectedBytes ?: -1L)
                put("status", t.status)
                put("progressBytes", t.progressBytes)
                put("totalBytes", t.totalBytes ?: -1L)
                put("error", t.error ?: "")
                put("createdAt", t.createdAt)
                put("targetPath", t.targetPath ?: "")
                put("pausedByWifi", t.pausedByWifi)
            })
        }
        prefs().edit().putString(KEY_DOWNLOAD_QUEUE, arr.toString()).apply()
    }

    private fun loadHistory() {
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
        val candidate = _state.value.tokenInput.trim().ifBlank { token().orEmpty() }
        if (candidate.isBlank()) {
            _state.update { it.copy(tokenCheck = GitHubApi.TokenCheck(false, message = "先输入或保存 token")) }
            emit("先输入或保存 token", true)
            return
        }
        _state.update { it.copy(tokenChecking = true, tokenCheck = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { GitHubApi.checkToken(candidate) }
            _state.update { it.copy(tokenChecking = false, tokenCheck = result) }
            if (result.ok) {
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
    private fun checkAppUpdateInternal(silent: Boolean, downloadIfNewer: Boolean) {
        if (_state.value.updateChecking) {
            if (downloadIfNewer) updateDownloadRequested = true
            return
        }
        _state.update { it.copy(updateChecking = true, updateError = null) }
        viewModelScope.launch {
            val release = withContext(Dispatchers.IO) {
                // 检查公开仓库的正式 Release 不需要用户凭据，始终走镜像候选，避免保存过 Token 后只能直连
                runCatching { GitHubApi.latestAppRelease(endpoints, null) }.getOrNull()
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
    private fun maybeAutoCheckAppUpdate() {
        // 点更新通知冷启动时，快照还没读完就把请求挂起，等 API 节点就绪再拉 Release
        if (updateDownloadRequested) {
            checkAppUpdateInternal(silent = true, downloadIfNewer = true)
            return
        }
        val app = getApplication<Application>()
        if (!UpdatePolicy.shouldAutoCheck(AppUpdateCenter.lastCheckedAt(app), System.currentTimeMillis())) return
        checkAppUpdateInternal(silent = true, downloadIfNewer = false)
    }

    private fun notifyUpdateIfNeeded(release: GitHubApi.AppUpdate) {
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
            emit("发布页缺少 SHA-256 摘要，已停用应用内自动更新；请到 GitHub 版本页手动下载", true)
            return
        }
        downloadAsset(u.downloadUrl, u.assetName, digest, u.assetSize)
        emit("开始下载更新 ${u.tagName}；完成后核对摘要并交给系统安装器")
    }

    private fun token(): String? = synchronized(tokenLock) {
        if (!tokenLoaded) {
            cachedToken = TokenStore.read(getApplication())
            tokenLoaded = true
        }
        cachedToken
    }

    private fun loadToken() {
        _state.update { it.copy(tokenSaved = !token().isNullOrBlank()) }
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
        if (v.any { it.isWhitespace() }) {
            emit("token 里不能有空格或换行，重新复制一次", true)
            return
        }
        val ok = TokenStore.save(getApplication(), v)
        if (!ok) {
            emit("保存失败：系统密钥库不可用，token 没有落盘", true)
            return
        }
        synchronized(tokenLock) {
            cachedToken = v
            tokenLoaded = true
        }
        _state.update { it.copy(tokenSaved = true, tokenInput = "", tokenCheck = null) }
        emit("token 已保存；之后接口请求只直连 api.github.com")
    }

    fun clearToken() {
        TokenStore.clear(getApplication())
        synchronized(tokenLock) {
            cachedToken = null
            tokenLoaded = true
        }
        _state.update { it.copy(tokenSaved = false, tokenInput = "", tokenCheck = null) }
        emit("已清除本机保存的 token")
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

    private fun checkOne(fav: Favorite): Favorite {
        val now = System.currentTimeMillis()
        return try {
            if (fav.isAuthor) checkAuthor(fav, now) else checkRepo(fav, now)
        } catch (e: Exception) {
            fav.copy(error = e.message ?: "请求失败", checkedAt = now)
        }
    }

    private fun checkAuthor(fav: Favorite, now: Long): Favorite {
        val repos = GitHubApi.ownerRepos(fav.name, endpoints, token())
        if (repos.isEmpty()) {
            return fav.copy(error = "没拉到仓库列表，接口请求失败或限流", checkedAt = now)
        }
        val since = Instant.ofEpochSecond(fav.baselineAt / 1000).toString()
        val fresh = repos.filter { it.isPublic }.mapNotNull { r ->
            if (r.isFork) return@mapNotNull null
            val created = r.createdAt ?: return@mapNotNull null
            if (created.compareTo(since) > 0) r.fullName else null
        }
        return fav.copy(updates = fresh, error = null, checkedAt = now)
    }

    private fun checkRepo(fav: Favorite, now: Long): Favorite {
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

    private fun loadFavorites() {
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

    private fun saveFavorites(list: List<Favorite>) {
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

    private fun addHistory(row: HistoryRow) {
        // 同一个链接的旧失败记录不保留，重试失败只留最新一条
        val kept = _state.value.history.filterNot { !it.ok && it.url == row.url }
        val rows = (listOf(row) + kept).take(MAX_HISTORY)
        persistHistory(rows)
        _state.update { it.copy(history = rows) }
    }

    private fun historyJson(rows: List<HistoryRow>): String {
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

    private fun persistHistory(rows: List<HistoryRow>) {
        prefs().edit().putString(KEY_HISTORY, historyJson(rows)).apply()
    }
}

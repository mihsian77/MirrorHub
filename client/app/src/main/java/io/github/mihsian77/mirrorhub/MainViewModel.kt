package io.github.mihsian77.mirrorhub

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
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
private const val TAG_DATE_FALLBACK_LIMIT = 40

private data class LoadedRepo(
    val info: GitHubApi.RepoInfo?,
    val versions: List<GitHubApi.VersionEntry>,
    val truncated: Boolean,
    val tagRefs: List<GitHubApi.TagRef>,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    private var endpoints: List<GitHubApi.ApiEndpoint> = emptyList()
    private var mirrorCandidates: List<Candidate> = emptyList()
    @Volatile private var downloadCancelled = false

    private val store by lazy { MirrorStore(getApplication<Application>()) }
    private val tagDateCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var snapshotText: String = ""
    @Volatile private var refreshing = false
    private val tokenLock = Any()
    @Volatile private var cachedToken: String? = null
    @Volatile private var tokenLoaded = false

    init {
        loadSnapshot()
        loadHistory()
        loadFavorites()
        loadToken()
        loadExportDir()
        loadExportFailures()
        refreshFiles()
    }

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
            val (cached, asset) = withContext(Dispatchers.IO) {
                store.read() to readAsset("mirrors.json")
            }
            val text = PoolRefresh.pickSnapshot(cached, asset)
            if (text.isNotBlank()) {
                applySnapshot(text)
            } else {
                loadBootstrapRows()
            }
            maybeRefresh(force = false)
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
                NodeRow(
                    id = c.id,
                    url = c.url,
                    urlTemplate = c.urlTemplate,
                    latencyMs = if (p?.ok != null) p.latencyMs else c.latencyMs,
                    capabilities = c.capabilities,
                    ok = p?.ok,
                    error = p?.error,
                    poolLatencyMs = c.latencyMs,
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
                if (outcome.got != null) {
                    store.write(outcome.got)
                    applySnapshot(outcome.got)
                    emit("节点数据已更新（${outcome.elapsedMs / 1000.0} 秒）")
                } else if (force) {
                    // 拉到了但更新时间和本地一样，就是「已最新」，别报成失败
                    if (outcome.sawAny) {
                        emit("已经是最新的一份（${outcome.elapsedMs / 1000.0} 秒）")
                    } else {
                        emit("没连上任何节点，先用手上这份", true)
                    }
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
        val local = _state.value.nodes.associate { it.id to ProbeRank(it.ok, it.latencyMs) }
        return rankCandidatesForDownload(use, local)
    }

    /** 节点测速：在本机挨个请求同一个 raw 小文件，测的是节点本身通不通、快不快，跟粘贴的链接无关 */
    /** 可用的按延迟排前面，没测的居中，失败的沉底 */
    private fun sortNodes(rows: List<NodeRow>): List<NodeRow> = rows.sortedWith(
        compareBy({ when (it.ok) { true -> 0; null -> 1; else -> 2 } }, { it.latencyMs ?: Int.MAX_VALUE })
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

    /** failedOnly=true 只重测上次失败的，换个网络环境后不用全量再跑一遍 */
    fun probe(failedOnly: Boolean = false) {
        if (_state.value.probing) return
        if (_state.value.refreshing) {
            emit("正在刷新节点，稍等一下再测", true)
            return
        }
        viewModelScope.launch {
            val all = mirrorCandidates.ifEmpty {
                _state.value.nodes.map { Candidate(it.id, it.url, it.urlTemplate, it.latencyMs) }
            }
            val picked = if (failedOnly) {
                val failed = _state.value.nodes.filter { it.ok == false }.map { it.id }.toSet()
                all.filter { it.id in failed }
            } else {
                all
            }
            if (picked.isEmpty()) {
                emit(if (failedOnly) "没有失败的节点要重测" else "没有节点可测", true)
                return@launch
            }
            val candidates = picked.sortedBy { it.latencyMs ?: Int.MAX_VALUE }
            _state.update { it.copy(probing = true, probeTotal = candidates.size, probeDone = 0) }
            try {
                val done = java.util.concurrent.atomic.AtomicInteger()
                Prober.probeAll(candidates) { r ->
                    val n = done.incrementAndGet()
                    _state.update { s ->
                        s.copy(
                            probeDone = n,
                            nodes = s.nodes.map { row ->
                                if (row.id != r.id) row else row.copy(
                                    // 失败就别留着上一次的延迟，否则排在前面看着像好节点
                                    latencyMs = if (r.ok) r.latencyMs?.toInt() else null,
                                    ok = r.ok,
                                    error = r.error,
                                )
                            },
                        )
                    }
                }
                _state.update { s ->
                    s.copy(
                        probing = false,
                        lastProbeAt = System.currentTimeMillis(),
                        nodes = sortNodes(s.nodes),
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(probing = false, probeTotal = 0, probeDone = 0) }
                emit("测速失败: ${e.message}", true)
            }
        }
    }

    fun download() {
        val s = _state.value
        if (s.downloading) return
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
        when (target.kind) {
            GitHubUrl.Kind.UNKNOWN -> emit("认不出这个地址，支持 Release、raw、blob、仓库和作者主页地址", true)
            GitHubUrl.Kind.REPO -> {
                emit("仓库地址没有单个文件，已打开它的文件列表")
                openRepo("${target.owner}/${target.repo}")
            }
            GitHubUrl.Kind.AUTHOR -> {
                emit("作者主页地址，已打开仓库列表")
                openAuthor(target.owner)
            }
            else -> {
                val fileName = target.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: "${target.repo}-${target.ref ?: "file"}"
                startDownload(s.input, target, fileName)
            }
        }
    }

    /** Release 资产的下载入口；expectedSha256 来自 GitHub 发布的 asset digest。 */
    fun downloadAsset(url: String, name: String, expectedSha256: String? = null) {
        if (_state.value.downloading) return
        val target = try {
            GitHubUrl.parse(url)
        } catch (e: Exception) {
            emit("链接解析失败", true)
            return
        }
        startDownload(url, target, name.ifBlank { url.substringAfterLast('/') }, expectedSha256)
    }

    /** 取消当前下载：留半截文件，下次同一链接还能 Range 续传。 */
    fun cancelDownload() {
        downloadCancelled = true
    }

    private fun startDownload(
        link: String,
        target: GitHubUrl,
        fileName: String,
        expectedSha256: String? = null,
    ) {
        val expectedDigest = FileHash.normalizeSha256(expectedSha256)
        viewModelScope.launch {
            val app = getApplication<Application>()
            downloadCancelled = false
            _state.update {
                it.copy(
                    downloading = true,
                    downloadName = fileName,
                    progressBytes = 0,
                    totalBytes = null,
                    speedBytes = 0,
                )
            }
            runCatching { DownloadKeepAliveService.start(app, fileName) }
            try {
                val outDir = File(app.getExternalFilesDir(null), "downloads")
                outDir.mkdirs()
                val safeName = DownloadFiles.sanitize(fileName)
                val finalFile = DownloadFiles.targetFile(outDir, safeName)
                val partFile = DownloadFiles.partFile(finalFile)

                // 300ms 一档算速度，太密会刷爆界面，太稀看着像卡住
                var windowAt = System.nanoTime()
                var windowBytes = 0L
                var lastNotifyAt = 0L
                val result = withContext(Dispatchers.IO) {
                    Downloader.download(
                        target, candidatesFor(target), partFile,
                        expectedSha256 = expectedDigest,
                        connections = 4,
                        onProgress = { bytes, total ->
                            val now = System.nanoTime()
                            val elapsedMs = (now - windowAt) / 1_000_000
                            if (elapsedMs >= 300) {
                                val speed = (bytes - windowBytes) * 1000 / elapsedMs
                                windowAt = now
                                windowBytes = bytes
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
                                        app, fileName, bytes, total ?: _state.value.totalBytes,
                                    )
                                }
                            }
                        },
                        shouldCancel = { downloadCancelled },
                    )
                }
                if (result.ok && DownloadFiles.finish(result.file, finalFile)) {
                    addHistory(
                        HistoryRow(
                            title = finalFile.name,
                            url = link,
                            file = finalFile.absolutePath,
                            bytes = finalFile.length(),
                            nodeId = result.nodeId,
                            at = System.currentTimeMillis(),
                            sha256 = result.sha256,
                            expectedSha256 = expectedDigest,
                            route = result.errors,
                        )
                    )
                    refreshFiles()
                    // 下载完直接落到文件管理页，文件就在眼前，不会"下了找不到"
                    _state.update {
                        it.copy(
                            downloading = false,
                            progressBytes = result.bytes,
                            totalBytes = result.bytes,
                            speedBytes = 0,
                            tab = TAB_DOWNLOADS,
                            authorView = null,
                            repoView = null,
                            authorOnTop = false,
                        )
                    }
                    emit(
                        if (expectedDigest != null) "下载完成：${finalFile.name}，SHA-256 已核对，已在「文件」页"
                        else "下载完成：${finalFile.name}，已在「文件」页"
                    )
                    maybeAutoExport(finalFile)
                } else if (result.cancelled) {
                    _state.update { it.copy(downloading = false, speedBytes = 0, totalBytes = null) }
                    emit(if (result.resumable) "已取消，已下的部分留着，下次续传" else "已取消，没有留下可续传的数据，下次重新开始")
                } else if (result.ok) {
                    val message = "下载完成但改不了文件名，文件还在 .part 里"
                    recordFailedDownload(link, finalFile.name, if (partFile.exists()) partFile.length() else 0L, message, expectedDigest)
                    _state.update { it.copy(downloading = false, speedBytes = 0) }
                    emit(message, true)
                } else {
                    val message = DownloadFailure.summary(result.errors, result.nodesTried, result.error)
                    recordFailedDownload(link, finalFile.name, if (partFile.exists()) partFile.length() else 0L, message, expectedDigest)
                    _state.update { it.copy(downloading = false, speedBytes = 0, totalBytes = null) }
                    emit("下载失败：$message", true)
                }
            } catch (e: Exception) {
                val message = DownloadFailure.label(e.message)
                recordFailedDownload(link, DownloadFiles.sanitize(fileName), 0L, message, expectedDigest)
                _state.update { it.copy(downloading = false, speedBytes = 0, totalBytes = null) }
                emit("下载失败：$message", true)
            } finally {
                runCatching { DownloadKeepAliveService.stop(app) }
            }
        }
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

    /** 失败记录点重试：把原链接填回首页再走同一套解析和下载 */
    fun retryDownload(row: HistoryRow) {
        if (_state.value.downloading) {
            emit("正在下载，完成或取消后再试", true)
            return
        }
        _state.update {
            it.copy(
                input = row.url,
                tab = TAB_HOME,
                authorView = null,
                repoView = null,
                authorOnTop = false,
                lastMessage = null,
                error = null,
            )
        }
        val expected = FileHash.normalizeSha256(row.expectedSha256)
        val target = runCatching { GitHubUrl.parse(row.url) }.getOrNull()
        if (expected != null && target != null && target.kind !in listOf(
                GitHubUrl.Kind.REPO, GitHubUrl.Kind.AUTHOR, GitHubUrl.Kind.UNKNOWN
            )
        ) {
            startDownload(row.url, target, row.title.ifBlank { row.url.substringAfterLast('/') }, expected)
        } else {
            download()
        }
    }

    fun clearFailedHistory() {
        val rows = _state.value.history.filter { it.ok }
        persistHistory(rows)
        _state.update { it.copy(history = rows) }
        emit("已清空失败记录")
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

    fun setFileFilter(category: String?) {
        _state.update { it.copy(fileFilter = category) }
    }

    /** 扫下载目录出真实文件列表，下载管理页的数据来源。 */
    fun refreshFiles() {
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                val dir = File(getApplication<Application>().getExternalFilesDir(null), "downloads")
                (dir.listFiles() ?: emptyArray())
                    .filter { it.isFile && !it.name.endsWith(".part") }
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
                        repos = page?.items ?: emptyList(),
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
            )
        }
        viewModelScope.launch {
            val parts = fullName.split('/', limit = 2)
            if (parts.size < 2) {
                _state.update { it.copy(repoView = RepoView(fullName, false, error = "项目名要写成 owner/repo")) }
                return@launch
            }
            val (owner, repo) = parts
            val data = withContext(Dispatchers.IO) {
                // 仓库信息、Release、tag 三路并发，别串着等三次往返
                coroutineScope {
                    val infoD = async { GitHubApi.repoInfo(owner, repo, endpoints, token()) }
                    val relD = async { GitHubApi.releases(owner, repo, endpoints, token()) }
                    val tagD = async { GitHubApi.tagsDetailed(owner, repo, endpoints, token()) }
                    val rels = relD.await()
                    val tgs = tagD.await()
                    val versions = GitHubApi.versionEntries(owner, repo, rels.items, tgs.items.map { it.name })
                    LoadedRepo(infoD.await(), versions, rels.truncated || tgs.truncated, tgs.items)
                }
            }
            val info = data.info
            val versions = data.versions
            val truncated = data.truncated
            val err = if (versions.isEmpty()) {
                "没拉到 Release 和 tag。可能项目没发布过，也可能接口请求失败；如果设置了 token，请求只直连 api.github.com，直连失败可到「收藏」页清除 token 改走镜像节点"
            } else null
            _state.update { s ->
                if (s.repoView?.fullName != fullName) s else s.copy(
                    repoView = RepoView(fullName, false, info, versions, truncated, err)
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

    fun retryRepo() {
        _state.value.repoView?.fullName?.let { openRepo(it) }
    }

    fun closeRepo() {
        _state.update { it.copy(repoView = null, authorOnTop = false) }
    }

    /** 翻译用户点开的公开英文文本；结果按原文缓存在本次会话里 */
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
            _state.update { state ->
                if (result.isNullOrBlank()) {
                    state.copy(
                        translating = state.translating - key,
                        translateErrors = state.translateErrors + (key to "翻译服务暂时不可用，可复制原文到翻译应用"),
                    )
                } else {
                    state.copy(
                        translating = state.translating - key,
                        translations = state.translations + (key to result),
                        translateErrors = state.translateErrors - key,
                    )
                }
            }
        }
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
            val tag = withContext(Dispatchers.IO) {
                GitHubApi.latestTag(parts[0], parts[1], endpoints, token())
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
            )
            saveFavorites(list)
            _state.update {
                it.copy(
                    favorites = list,
                    favMessage = if (tag == null) "已收藏，没拿到当前 tag，下次刷新先记基线" else "已收藏",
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
        _state.update { it.copy(tokenInput = value) }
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
        _state.update { it.copy(tokenSaved = true, tokenInput = "") }
        emit("token 已保存；之后接口请求只直连 api.github.com")
    }

    fun clearToken() {
        TokenStore.clear(getApplication())
        synchronized(tokenLock) {
            cachedToken = null
            tokenLoaded = true
        }
        _state.update { it.copy(tokenSaved = false, tokenInput = "") }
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
            val knownTag = if (type == "repo") {
                val parts = name.split('/', limit = 2)
                withContext(Dispatchers.IO) { GitHubApi.latestTag(parts[0], parts[1], endpoints, token()) }
            } else null
            val list = s.favorites + Favorite(
                key = key,
                type = type,
                name = name,
                baselineAt = System.currentTimeMillis(),
                knownTag = knownTag,
                updates = emptyList(),
                checkedAt = 0,
                error = null,
            )
            saveFavorites(list)
            val msg = if (type == "repo" && knownTag == null) {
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
            val updated = withContext(Dispatchers.IO) {
                // 收藏多的时候串行检查要排很久，限 4 路并发
                coroutineScope {
                    val gate = kotlinx.coroutines.sync.Semaphore(4)
                    snapshot
                        .map { fav -> async { gate.withPermit { checkOne(fav) } } }
                        .awaitAll()
                }
            }
            saveFavorites(updated)
            _state.update { it.copy(favorites = updated, favChecking = false) }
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
        val fresh = repos.mapNotNull { r ->
            if (r.isFork) return@mapNotNull null
            val created = r.createdAt ?: return@mapNotNull null
            if (created.compareTo(since) > 0) r.fullName else null
        }
        return fav.copy(updates = fresh, error = null, checkedAt = now)
    }

    private fun checkRepo(fav: Favorite, now: Long): Favorite {
        val parts = fav.name.split('/', limit = 2)
        if (parts.size < 2) return fav.copy(error = "项目名要写成 owner/repo", checkedAt = now)
        val tag = GitHubApi.latestTag(parts[0], parts[1], endpoints, token())
        if (tag == null) {
            return fav.copy(error = "没拿到 tag，可能项目没打过 tag，或者接口请求失败", checkedAt = now)
        }
        return when {
            fav.knownTag == null -> fav.copy(knownTag = tag, updates = emptyList(), error = null, checkedAt = now)
            fav.knownTag != tag -> fav.copy(knownTag = tag, updates = listOf(tag), error = null, checkedAt = now)
            else -> fav.copy(error = null, checkedAt = now)
        }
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

    private fun persistHistory(rows: List<HistoryRow>) {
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
        prefs().edit().putString(KEY_HISTORY, arr.toString()).apply()
    }
}

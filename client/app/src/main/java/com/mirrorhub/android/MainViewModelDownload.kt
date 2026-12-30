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
import kotlinx.coroutines.delay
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

internal fun DownloadTask.isBlockedByPolicy(): Boolean = RepoAccessPolicy.isBlockedUrl(url)

internal fun MainViewModel.download() {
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
        if (DirectLink.hasHttpScheme(s.input)) {
            emit("链接无效：缺少主机名或格式不对", true)
            return
        }
        // 不是完整链接就按作者 / 项目名搜，用户不必记 URL 格式
        search(s.input)
        return
    }
    if (RepoAccessPolicy.isBlockedTarget(target)) {
        emit(RepoAccessPolicy.BLOCKED_MESSAGE, true)
        return
    }
    when (target.kind) {
        GitHubUrl.Kind.REPO -> {
            emit("仓库地址没有单个文件，已打开它的文件列表")
            openRepo("${target.owner}/${target.repo}")
        }
        GitHubUrl.Kind.AUTHOR -> {
            emit("用户/组织主页地址，已打开仓库列表")
            openAuthor(target.owner)
        }
        GitHubUrl.Kind.RELEASE_PAGE -> {
            emit("这是 Release 页面，不是文件直链，已打开仓库版本列表，点资产下载")
            openRepo("${target.owner}/${target.repo}")
        }
        GitHubUrl.Kind.DIRECT -> startDirectFromInput(target)
        GitHubUrl.Kind.UNSUPPORTED -> emit("暂只支持 HTTP(S) 直链，不支持 ${target.owner} 链接", true)
        else -> {
            val fileName = target.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: "${target.repo}-${target.ref ?: "file"}"
            // 用规范化后的地址：blob 已转 raw，查询串和锚点已去掉
            startDownload(target.original, fileName)
        }
    }
}

/** 首页粘贴直链后的异步探测：只更新预览，不自动开始下载。 */
internal fun MainViewModel.probeDirectLink(url: String) {
    if (url.isBlank()) return
    val seq = ++directProbeSeq
    _state.update { s ->
        if (s.directPreview.url == url && s.directPreview.loading) s
        else s.copy(directPreview = DirectPreview(url = url, loading = true))
    }
    viewModelScope.launch {
        delay(350)
        if (seq != directProbeSeq) return@launch
        val result = withContext(Dispatchers.IO) { runCatching { DirectDownloader.probe(url) } }
        if (seq != directProbeSeq) return@launch
        val probe = result.getOrNull()
        val error = result.exceptionOrNull()
        val code = when {
            probe != null -> null
            error is DirectException -> error.code
            else -> DirectDownloader.errorCode(error ?: Exception())
        }
        _state.update { s ->
            if (s.directPreview.url != url) s
            else s.copy(directPreview = DirectPreview(url = url, loading = false, probe = probe, errorCode = code))
        }
    }
}

internal fun MainViewModel.startDirectFromInput(target: GitHubUrl) {
    if (_state.value.directPreparing) {
        emit("正在探测源站，稍等", true)
        return
    }
    val preview = _state.value.directPreview.takeIf { it.url == target.original && !it.loading }
    val blocked = preview?.errorCode
    if (blocked == DirectFailure.HTML_PAGE || blocked == DirectFailure.BLOCKED_HOST) {
        emit("源站直连失败：${DirectFailure.message(blocked)}", true)
        return
    }
    val cached = preview?.probe
    if (cached != null) {
        startDirectDownload(target, cached)
        return
    }
    _state.update { it.copy(directPreparing = true) }
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { runCatching { DirectDownloader.probe(target.original) } }
        _state.update { it.copy(directPreparing = false) }
        val probe = result.getOrNull()
        if (probe == null) {
            val error = result.exceptionOrNull()
            val code = if (error is DirectException) error.code else DirectDownloader.errorCode(error ?: Exception())
            emit("源站直连失败：${DirectFailure.message(code)}", true)
            return@launch
        }
        startDirectDownload(target, probe)
    }
}

internal fun MainViewModel.startDirectDownload(target: GitHubUrl, probe: DirectProbe) {
    val title = DirectLink.sanitizeName(probe.fileName.ifBlank { target.fileName ?: DirectLink.FALLBACK_NAME })
    startDownload(target.original, title, expectedBytes = probe.size, kind = KIND_DIRECT)
}

/** 系统分享进来的文本：挑出第一条 GitHub 链接，能识别就直接进入下载/打开仓库。 */
internal fun MainViewModel.handleSharedText(raw: String) {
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
        emit("分享内容里没认出下载链接，已放进输入框")
        return
    }
    if (target.kind == GitHubUrl.Kind.UNSUPPORTED) {
        emit("暂只支持 HTTP(S) 直链，不支持 ${target.owner} 链接", true)
        return
    }
    if (RepoAccessPolicy.isBlockedTarget(target)) {
        emit(RepoAccessPolicy.BLOCKED_MESSAGE, true)
        return
    }
    emit("已接收分享链接")
    download()
}

/** Release 资产的下载入口；expectedSha256 来自 GitHub 发布的 asset digest，expectedBytes 用于下载前空间预检。 */
internal fun MainViewModel.downloadAsset(url: String, name: String, expectedSha256: String? = null, expectedBytes: Long? = null) {
    startDownload(url, name.ifBlank { url.substringAfterLast('/') }, expectedSha256, expectedBytes)
}

/** 取消当前下载：从队列移除，留半截文件，下次同一链接还能 Range 续传。 */
internal fun MainViewModel.cancelDownload() {
    cancelRequested = true
    downloadCancelled = true
}

/** 暂停当前下载：停连接但把任务留在队列，继续时复用 .part 续传。 */
internal fun MainViewModel.pauseDownload() {
    if (!_state.value.downloading) return
    pauseRequested = true
    downloadCancelled = true
}

internal fun MainViewModel.resumeTask(id: Long) {
    val task = _state.value.downloadQueue.firstOrNull { it.id == id } ?: return
    if (task.status != "paused") return
    if (task.isBlockedByPolicy()) {
        discardTaskPart(task)
        removeTask(task.id)
        emit(RepoAccessPolicy.BLOCKED_MESSAGE, true)
        return
    }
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
internal fun MainViewModel.cancelTask(id: Long) {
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
internal fun MainViewModel.clearIdleQueue() {
    val idle = _state.value.downloadQueue.filter { it.status != "running" }
    idle.filter { it.status == "paused" }.forEach { discardTaskPart(it) }
    _state.update { s ->
        s.copy(downloadQueue = s.downloadQueue.filter { it.status == "running" })
    }
    persistQueue()
    emit("已清空等待中的任务")
}

internal fun MainViewModel.setWifiOnly(enabled: Boolean) {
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
internal fun MainViewModel.handleNetworkChanged() {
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

internal fun MainViewModel.loadWifiOnly() {
    _state.update { it.copy(wifiOnly = prefs().getBoolean(KEY_WIFI_ONLY, false)) }
}

internal fun MainViewModel.loadConnections() {
    val saved = prefs().getInt(KEY_CONNECTIONS, 4)
    _state.update { it.copy(connections = if (saved in setOf(2, 4, 8)) saved else 4) }
}

/** 并发连接数只影响之后新开始的下载，已经跑着的任务不中途改线程数。 */
internal fun MainViewModel.setConnections(value: Int) {
    if (value !in setOf(2, 4, 8)) return
    prefs().edit().putInt(KEY_CONNECTIONS, value).apply()
    _state.update { it.copy(connections = value) }
    emit("已设为 $value 个并发连接，新任务生效")
}

internal fun MainViewModel.loadProbeLowData() {
    _state.update { it.copy(probeLowData = prefs().getBoolean(KEY_PROBE_LOW_DATA, false)) }
}

internal fun MainViewModel.setProbeLowData(enabled: Boolean) {
    prefs().edit().putBoolean(KEY_PROBE_LOW_DATA, enabled).apply()
    _state.update { it.copy(probeLowData = enabled) }
    emit(if (enabled) "已开启省流测速：只测延迟，不下载 512KB 吞吐样本" else "已关闭省流测速：延迟 + 512KB 吞吐")
}

internal fun MainViewModel.isOnWifi(): Boolean {
    val caps = connectivity?.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
    val wired = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    return wired && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

internal fun MainViewModel.downloadDir(): File =
    File(getApplication<Application>().getExternalFilesDir(null), "downloads").apply { mkdirs() }

internal fun MainViewModel.reservedTargetNames(): Set<String> =
    _state.value.downloadQueue.mapNotNull { it.targetPath?.takeIf { path -> path.isNotBlank() } }
        .map { File(it).name }
        .toSet()

internal fun MainViewModel.discardTaskPart(task: DownloadTask) {
    val path = task.targetPath?.takeIf { it.isNotBlank() } ?: return
    val target = File(path)
    if (!target.exists()) DownloadFiles.discardPart(DownloadFiles.partFile(target))
}

internal fun MainViewModel.startDownload(
    link: String,
    fileName: String,
    expectedSha256: String? = null,
    expectedBytes: Long? = null,
    kind: String = KIND_GITHUB,
    appUpdatePackage: String? = null,
) {
    val parsedTarget = runCatching { GitHubUrl.parse(link) }.getOrNull()
    if (parsedTarget != null && RepoAccessPolicy.isBlockedTarget(parsedTarget)) {
        emit(RepoAccessPolicy.BLOCKED_MESSAGE, true)
        return
    }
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
        kind = kind,
        expectedSha256 = expectedDigest,
        status = "queued",
        totalBytes = size,
        expectedBytes = size,
        targetPath = targetPath,
        appUpdatePackage = appUpdatePackage,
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
internal fun MainViewModel.spaceErrorFor(task: DownloadTask): String? {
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

internal fun MainViewModel.dropBlockedQueueTasks(): Int {
    val blocked = _state.value.downloadQueue.filter { it.status != "running" && it.isBlockedByPolicy() }
    if (blocked.isEmpty()) return 0
    blocked.forEach { if (it.status == "paused") discardTaskPart(it) }
    val ids = blocked.map { it.id }.toSet()
    _state.update { s -> s.copy(downloadQueue = s.downloadQueue.filterNot { it.id in ids }) }
    persistQueue()
    return blocked.size
}

internal fun MainViewModel.pumpQueue() {
    if (queueRunning) return
    val dropped = dropBlockedQueueTasks()
    if (dropped > 0) emit("$dropped 个任务所属仓库不在开放范围内，已移出下载队列", true)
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

internal fun MainViewModel.runTask(task: DownloadTask) {
    if (task.isBlockedByPolicy()) {
        discardTaskPart(task)
        removeTask(task.id)
        emit(RepoAccessPolicy.BLOCKED_MESSAGE, true)
        queueRunning = false
        pumpQueue()
        return
    }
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
            val isDirectTask = task.kind == KIND_DIRECT || target.kind == GitHubUrl.Kind.DIRECT

            // 300ms 一档算速度，太密会刷爆界面，太稀看着像卡住
            var windowAt = System.nanoTime()
            var windowBytes = resumeBytes
            var lastNotifyAt = 0L
            val onProgress: (Long, Long?) -> Unit = { bytes, total ->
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
            }
            val onNodeStart: (String) -> Unit = { nodeId ->
                patchTask(task.id, persist = false) { it.copy(nodeId = nodeId) }
                _state.update { it.copy(activeNodeId = nodeId) }
            }
            val result = withContext(Dispatchers.IO) {
                if (isDirectTask) {
                    DirectDownloader.download(
                        target.original, partFile,
                        expectedSha256 = task.expectedSha256,
                        expectedBytes = task.expectedBytes,
                        connections = _state.value.connections,
                        onProgress = onProgress,
                        onNodeStart = onNodeStart,
                        shouldCancel = { downloadCancelled },
                    )
                } else {
                    Downloader.download(
                        target, candidatesFor(target), partFile,
                        expectedSha256 = task.expectedSha256,
                        expectedBytes = task.expectedBytes,
                        connections = _state.value.connections,
                        directUrl = target.original,
                        sourceUrl = task.url,
                        onProgress = onProgress,
                        onNodeStart = onNodeStart,
                        shouldCancel = { downloadCancelled },
                    )
                }
            }
            when {
                pauseRequested && !cancelRequested -> {
                    val kept = DownloadFiles.resumableBytes(partFile)
                    val resumed = result.resumable || kept > 0L
                    val shownBytes = if (resumed) maxOf(result.bytes, kept) else 0L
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
                            progressBytes = if (resumed) maxOf(result.bytes, kept) else 0L,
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
                    val appUpdatePkg = task.appUpdatePackage
                    _state.update {
                        it.copy(
                            downloading = false,
                            progressBytes = result.bytes,
                            totalBytes = result.bytes,
                            speedBytes = 0,
                            activeNodeId = null,
                            tab = if (appUpdatePkg != null) it.tab else TAB_DOWNLOADS,
                            authorView = if (appUpdatePkg != null) it.authorView else null,
                            repoView = if (appUpdatePkg != null) it.repoView else null,
                            authorOnTop = if (appUpdatePkg != null) it.authorOnTop else false,
                        )
                    }
                    runCatching {
                        DownloadKeepAliveService.notifyComplete(app, finalFile.name, task.expectedSha256 != null)
                    }
                    if (appUpdatePkg != null) {
                        handleAppUpdateDownloaded(appUpdatePkg, finalFile, task.expectedSha256 != null)
                    } else {
                        emit(
                            if (task.expectedSha256 != null) "下载完成：${finalFile.name}，SHA-256 已核对，已在「文件」页"
                            else "下载完成：${finalFile.name}，已在「文件」页"
                        )
                        maybeAutoExport(finalFile)
                    }
                    val update = _state.value.updateInfo
                    if (appUpdatePkg == null && update != null && update.downloadUrl == task.url) {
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
                    val base = DownloadFailure.summary(result.errors, result.nodesTried, result.error)
                    val message = if (isDirectTask) "源站直连失败：$base" else base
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

internal fun MainViewModel.patchTask(id: Long, persist: Boolean = true, transform: (DownloadTask) -> DownloadTask) {
    _state.update { s -> s.copy(downloadQueue = s.downloadQueue.map { if (it.id == id) transform(it) else it }) }
    if (persist) persistQueue()
}

internal fun MainViewModel.removeTask(id: Long) {
    _state.update { s -> s.copy(downloadQueue = s.downloadQueue.filterNot { it.id == id }) }
    persistQueue()
}

internal fun MainViewModel.recordFailedDownload(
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
internal fun MainViewModel.retryDownload(row: HistoryRow) {
    val expected = FileHash.normalizeSha256(row.expectedSha256)
    val target = runCatching { GitHubUrl.parse(row.url) }.getOrNull()
    if (target != null && target.kind !in listOf(
            GitHubUrl.Kind.REPO, GitHubUrl.Kind.AUTHOR, GitHubUrl.Kind.UNKNOWN,
            GitHubUrl.Kind.RELEASE_PAGE, GitHubUrl.Kind.UNSUPPORTED,
        )
    ) {
        val kind = if (target.kind == GitHubUrl.Kind.DIRECT) KIND_DIRECT else KIND_GITHUB
        startDownload(row.url, row.title.ifBlank { row.url.substringAfterLast('/') }, expected, kind = kind)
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
internal fun MainViewModel.retryAllFailed() {
    val failed = _state.value.history.filter { !it.ok }
    if (failed.isEmpty()) return
    var queued = 0
    var skippedBlocked = 0
    val queuedUrls = mutableSetOf<String>()
    for (row in failed) {
        val target = runCatching { GitHubUrl.parse(row.url) }.getOrNull() ?: continue
        if (target.kind in listOf(
                GitHubUrl.Kind.REPO, GitHubUrl.Kind.AUTHOR, GitHubUrl.Kind.UNKNOWN,
                GitHubUrl.Kind.RELEASE_PAGE, GitHubUrl.Kind.UNSUPPORTED,
            )
        ) continue
        if (RepoAccessPolicy.isBlockedTarget(target)) {
            skippedBlocked++
            continue
        }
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
            kind = if (target.kind == GitHubUrl.Kind.DIRECT) KIND_DIRECT else KIND_GITHUB,
            expectedSha256 = expected,
            status = "queued",
            targetPath = targetPath,
        )
        _state.update { s -> s.copy(downloadQueue = s.downloadQueue + task) }
        queuedUrls += row.url
        queued++
    }
    if (queued == 0) {
        if (skippedBlocked > 0) emit("有 $skippedBlocked 条失败记录属于未开放仓库，未加入队列", true)
        else emit("失败记录都已在队列里，没有新增任务", true)
        return
    }
    persistQueue()
    val history = _state.value.history.filterNot { !it.ok && it.url in queuedUrls }
    persistHistory(history)
    _state.update { it.copy(history = history) }
    if (skippedBlocked > 0) emit("已把 $queued 个失败任务重新排队，跳过 $skippedBlocked 条未开放仓库记录")
    else emit("已把 $queued 个失败任务重新排队")
    pumpQueue()
}

internal fun MainViewModel.clearFailedHistory() {
    val rows = _state.value.history.filter { it.ok }
    persistHistory(rows)
    _state.update { it.copy(history = rows) }
    emit("已清空失败记录")
    if (_state.value.settingsOpen) refreshDataStats()
}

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
import java.util.UUID

internal fun MainViewModel.openSettings() {
    _state.update { it.copy(settingsOpen = true, settingsTab = "about", lastMessage = null, error = null) }
    refreshUpdateStatus()
    refreshDataStats()
}

internal fun MainViewModel.openSettingsAbout() {
    _state.update { it.copy(settingsOpen = true, settingsTab = "about", lastMessage = null, error = null) }
    refreshUpdateStatus()
    refreshDataStats()
}

internal fun MainViewModel.refreshUpdateStatus() {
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

internal fun MainViewModel.openFeedback() {
    _state.update { it.copy(settingsOpen = true, settingsTab = "feedback", lastMessage = null, error = null) }
    loadFeedbackConfig()
}

internal fun MainViewModel.closeSettings() {
    _state.update { it.copy(settingsOpen = false, feedbackPendingSubmit = false) }
}

internal fun MainViewModel.setSettingsTab(tab: String) {
    val normalized = when (tab) {
        "data" -> "data"
        "feedback" -> "feedback"
        else -> "about"
    }
    _state.update { it.copy(settingsTab = normalized) }
    if (normalized == "feedback") loadFeedbackConfig()
    if (normalized == "about") refreshUpdateStatus()
}

/** 远端 feedback.json 决定中继地址；从中性服务拉取并验签，失败就退回安装包内置配置。 */
internal fun MainViewModel.loadFeedbackConfig(force: Boolean = false) {
    val current = _state.value
    if (current.feedbackConfigLoading || (current.feedbackConfigLoaded && !force)) return
    _state.update { it.copy(feedbackConfigLoading = true) }
    val app = getApplication<Application>()
    viewModelScope.launch {
        val remote = withContext(Dispatchers.IO) {
            runCatching { FeedbackConfigFetcher.fetch() }.getOrNull()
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
                        feedbackError = "提交通道尚未配置；可以复制内容或用系统分享",
                        feedbackSubmitted = false,
                    )
                }
            }
        }
    }
}

internal fun MainViewModel.onFeedbackKindChange(kind: String) {
    if (kind != Feedback.KIND_BUG && kind != Feedback.KIND_NODE) return
    _state.update { it.copy(feedbackKind = kind, feedbackError = null, feedbackSubmitted = false) }
}

internal fun MainViewModel.onFeedbackTitleChange(value: String) { _state.update { it.copy(feedbackTitle = value.take(Feedback.MAX_TITLE), feedbackError = null) } }
internal fun MainViewModel.onFeedbackContentChange(value: String) { _state.update { it.copy(feedbackContent = value.take(Feedback.MAX_CONTENT), feedbackError = null) } }
internal fun MainViewModel.onFeedbackNodeUrlChange(value: String) { _state.update { it.copy(feedbackNodeUrl = value.take(Feedback.MAX_NODE_URL + 20), feedbackError = null) } }
internal fun MainViewModel.onFeedbackContactChange(value: String) { _state.update { it.copy(feedbackContact = value.take(Feedback.MAX_CONTACT), feedbackError = null) } }

internal fun MainViewModel.feedbackDraft(): FeedbackDraft {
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

internal fun MainViewModel.feedbackShareText(): String {
    val draft = feedbackDraft()
    return "${Feedback.effectiveTitle(draft)}\n\n${Feedback.buildBody(draft)}"
}

internal fun MainViewModel.submitFeedback() {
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

internal fun MainViewModel.submitFeedbackToRelays(draft: FeedbackDraft, urls: List<String>) {
    _state.update {
        it.copy(
            feedbackSending = true,
            feedbackPendingSubmit = false,
            feedbackError = null,
            feedbackSubmitted = false,
        )
    }
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            val requestId = UUID.randomUUID().toString()
            var last = Feedback.SubmitResult(false, error = "反馈提交失败，请稍后再试")
            for (url in urls) {
                val r = Feedback.submit(url, draft, requestId = requestId)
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
                    feedbackError = null,
                )
            }
            emit("反馈已提交")
        } else {
            _state.update {
                it.copy(
                    feedbackSending = false,
                    feedbackSubmitted = false,
                    feedbackError = result.error ?: "反馈提交失败，请稍后再试",
                )
            }
        }
    }
}

internal fun MainViewModel.resetFeedbackForm() {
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
        )
    }
}

/** 重算本机占用并刷新诊断摘要；内容都在本机拼，不写日志也不上传。 */
internal fun MainViewModel.refreshDataStats() {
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

internal fun MainViewModel.computeDataStats(): DataStats {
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

internal fun MainViewModel.clearTranslationCache() {
    if (_state.value.translating.isNotEmpty()) {
        emit("有翻译请求进行中，稍后再清理", true)
        return
    }
    prefs().edit().remove(KEY_TRANSLATIONS).apply()
    _state.update { it.copy(translations = emptyMap(), translateErrors = emptyMap()) }
    emit("翻译缓存已清理")
    if (_state.value.settingsOpen) refreshDataStats()
}

internal fun MainViewModel.clearProbeCache() {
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

internal fun MainViewModel.clearRecentSearches() {
    prefs().edit().remove(KEY_RECENT_SEARCH).apply()
    _state.update { it.copy(recentSearches = emptyList()) }
    emit("最近搜索已清理")
    if (_state.value.settingsOpen) refreshDataStats()
}

/** 只删下载目录里没被当前队列引用的 .part/.meta/.meta.tmp，已完成文件与队列片段不动。 */
internal fun MainViewModel.cleanOrphanParts() {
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

internal fun MainViewModel.openFile(path: String) {
    val file = File(path)
    if (!file.exists()) {
        emit("文件不在了，可能被清理掉了")
        refreshFiles()
        return
    }
    val ok = FileOpener.open(getApplication(), file)
    if (!ok) emit("没有能打开这种文件的应用，可以试试分享")
}

internal fun MainViewModel.shareFile(path: String) {
    val file = File(path)
    if (!file.exists()) {
        emit("文件不在了，可能被清理掉了")
        refreshFiles()
        return
    }
    if (!FileOpener.share(getApplication(), file)) emit("分享失败")
}

internal fun MainViewModel.deleteFile(path: String) {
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
internal fun MainViewModel.deleteFiles(paths: Collection<String>) {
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

internal fun MainViewModel.setFileFilter(category: String?) {
    _state.update { it.copy(fileFilter = category) }
}

internal fun MainViewModel.setFileQuery(value: String) {
    _state.update { it.copy(fileQuery = value) }
}

internal fun MainViewModel.setFileSort(sort: String) {
    _state.update { it.copy(fileSort = sort) }
}

/** 文件对应的来源链接（从下载记录里找），外部工具衔接用。 */
internal fun MainViewModel.sourceUrlOf(path: String): String? =
    _state.value.history.firstOrNull { it.ok && it.file == path }?.url

internal fun MainViewModel.canOpenInObtainium(path: String): Boolean {
    val url = sourceUrlOf(path) ?: return false
    return FileOpener.obtainiumIntent(getApplication(), url) != null
}

internal fun MainViewModel.canOpenInAppManager(path: String): Boolean {
    val file = File(path)
    return FileOpener.appManagerIntent(getApplication(), file) != null
}

internal fun MainViewModel.openInObtainium(path: String) {
    val url = sourceUrlOf(path)
    if (url.isNullOrBlank()) {
        emit("没有找到这个文件的 GitHub 来源，无法交给 Obtainium", true)
        return
    }
    if (!FileOpener.openObtainium(getApplication(), url)) {
        emit("没有检测到可接收链接的 Obtainium", true)
    }
}

internal fun MainViewModel.openInAppManager(path: String) {
    val file = File(path)
    if (!FileOpener.openAppManager(getApplication(), file)) {
        emit("没有检测到可检查 APK 的 AppManager，或系统不允许外部应用打开", true)
    }
}

internal fun MainViewModel.installWithSystem(path: String) {
    val file = File(path)
    if (!file.name.lowercase().endsWith(".apk") || !file.isFile) {
        emit("没有可用的系统安装器，或文件不是 APK", true)
        return
    }
    val app = getApplication<Application>()
    viewModelScope.launch {
        val info = withContext(Dispatchers.IO) { ApkInspector.inspect(file).info }
        if (!FileOpener.installApk(app, file)) {
            emit("没有可用的系统安装器，或文件不是 APK", true)
            return@launch
        }
        if (info != null) registerInstallCandidate(path, info)
    }
}

/** 扫下载目录出真实文件列表，下载管理页的数据来源。 */
internal fun MainViewModel.refreshFiles() {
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

package com.mirrorhub.android

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal const val KEY_APP_REGISTRY = "installed_apps"
internal const val KEY_APP_UPDATE_LAST_CHECK = "app_update_last_check"

internal fun MainViewModel.loadAppRegistry() {
    val raw = prefs().getString(KEY_APP_REGISTRY, null)
    val apps = decodeAppRegistry(raw)
    val last = prefs().getLong(KEY_APP_UPDATE_LAST_CHECK, 0L).takeIf { it > 0L }
    _state.update { it.copy(apps = apps, appsLastCheckedAt = last) }
}

internal fun MainViewModel.persistAppRegistry(apps: List<InstalledAppEntry> = _state.value.apps) {
    prefs().edit().putString(KEY_APP_REGISTRY, encodeAppRegistry(apps)).apply()
}

internal fun encodeAppRegistry(apps: List<InstalledAppEntry>): String {
    val arr = JSONArray()
    apps.forEach { app ->
        arr.put(JSONObject().apply {
            put("package_name", app.packageName)
            put("label", app.label)
            put("version_name", app.versionName)
            put("version_code", app.versionCode)
            put("signer_sha256", app.signerSha256 ?: JSONObject.NULL)
            put("signer_count", app.signerCount)
            put("repo_full_name", app.repoFullName ?: JSONObject.NULL)
            put("source", app.source)
            put("installed", app.installed ?: JSONObject.NULL)
            put("local_apk_path", app.localApkPath ?: JSONObject.NULL)
            put("skipped_tag", app.skippedTag ?: JSONObject.NULL)
            put("added_at", app.addedAt)
            put("verified_at", app.verifiedAt ?: JSONObject.NULL)
        })
    }
    return arr.toString()
}

internal fun decodeAppRegistry(raw: String?): List<InstalledAppEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    val out = mutableListOf<InstalledAppEntry>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val pkg = o.optString("package_name", "").takeIf { it.isNotBlank() } ?: continue
        out += InstalledAppEntry(
            packageName = pkg,
            label = o.optString("label", "").ifBlank { pkg },
            versionName = o.optString("version_name", ""),
            versionCode = o.optLong("version_code", 0L),
            signerSha256 = o.nullableAppString("signer_sha256"),
            signerCount = o.optInt("signer_count", 1).coerceAtLeast(1),
            repoFullName = o.nullableAppString("repo_full_name"),
            source = o.optString("source", "scan").ifBlank { "scan" },
            installed = if (o.has("installed") && !o.isNull("installed")) o.optBoolean("installed") else null,
            localApkPath = o.nullableAppString("local_apk_path"),
            skippedTag = o.nullableAppString("skipped_tag"),
            addedAt = o.optLong("added_at", 0L),
            verifiedAt = (o.opt("verified_at") as? Number)?.toLong(),
        )
    }
    return out
}

internal fun JSONObject.nullableAppString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key, "").takeIf { it.isNotBlank() && it != "null" }
}

/** 从桌面应用列表或仓库 APK 检查结果登记；保留已有仓库关联与跳过版本。 */
internal fun MainViewModel.upsertAppEntry(
    packageName: String,
    source: String,
    info: ApkInfo? = null,
    device: DeviceAppInfo? = null,
    path: String? = null,
    repoFullName: String? = null,
    label: String? = null,
    installStatus: Boolean? = null,
): InstalledAppEntry {
    val now = System.currentTimeMillis()
    val existing = _state.value.apps.firstOrNull { it.packageName == packageName }
    val mergedLabel = device?.label?.takeIf { it.isNotBlank() }
        ?: label?.takeIf { it.isNotBlank() }
        ?: info?.label?.takeIf { it.isNotBlank() }
        ?: existing?.label?.takeIf { it.isNotBlank() }
        ?: packageName
    val entry = InstalledAppEntry(
        packageName = packageName,
        label = mergedLabel,
        versionName = device?.versionName ?: existing?.versionName?.takeIf { it.isNotBlank() } ?: info?.versionName.orEmpty(),
        versionCode = device?.versionCode ?: existing?.versionCode?.takeIf { it > 0L } ?: info?.versionCode ?: 0L,
        signerSha256 = device?.signerSha256 ?: existing?.signerSha256 ?: info?.signerSha256,
        signerCount = (device?.signerCount?.takeIf { it > 0 } ?: existing?.signerCount ?: info?.signerCount ?: 1).coerceAtLeast(1),
        repoFullName = existing?.repoFullName ?: repoFullName,
        source = existing?.source ?: source,
        installed = installStatus ?: (if (device != null) true else existing?.installed),
        localApkPath = path ?: existing?.localApkPath,
        skippedTag = existing?.skippedTag,
        addedAt = existing?.addedAt?.takeIf { it > 0L } ?: now,
        verifiedAt = if (device != null) now else existing?.verifiedAt,
    )
    val next = (_state.value.apps.filterNot { it.packageName == packageName } + entry)
        .sortedBy { it.label.lowercase() }
    _state.update { it.copy(apps = next) }
    persistAppRegistry(next)
    return entry
}

/** 只刷新已登记包名的安装状态；不扫描桌面应用。 */
internal fun MainViewModel.refreshInstalledApps(notify: Boolean = false) {
    val entries = _state.value.apps
    if (entries.isEmpty()) {
        if (notify) emit("还没有登记应用")
        return
    }
    val ctx = getApplication<android.app.Application>()
    viewModelScope.launch {
        val now = System.currentTimeMillis()
        val found = withContext(Dispatchers.IO) {
            entries.associate { it.packageName to InstalledApps.lookup(ctx, it.packageName) }
        }
        var changed = false
        _state.update { s ->
            val next = s.apps.map { e ->
                val d = found[e.packageName]
                val updated = if (d != null) {
                    e.copy(
                        label = d.label.ifBlank { e.label },
                        versionName = d.versionName,
                        versionCode = d.versionCode,
                        signerSha256 = d.signerSha256 ?: e.signerSha256,
                        signerCount = d.signerCount.coerceAtLeast(1),
                        installed = true,
                        verifiedAt = now,
                    )
                } else {
                    e.copy(installed = false)
                }
                if (updated != e) changed = true
                updated
            }
            s.copy(apps = next)
        }
        if (changed) persistAppRegistry()
        if (notify) emit("已刷新已安装状态")
    }
}

/** Activity onResume：用户从系统安装器返回后核对已登记应用版本。 */
fun MainViewModel.onHostResume() {
    refreshInstalledApps()
    maybeRefreshGithubToken()
}

/** 用户明确点击才扫描桌面可见应用，并登记到本机清单。 */
internal fun MainViewModel.scanInstalledApps() {
    if (_state.value.appsScanning) return
    val ctx = getApplication<android.app.Application>()
    _state.update { it.copy(appsScanning = true) }
    viewModelScope.launch {
        val apkRepo = _state.value.apkCache.entries.associate { (repo, info) -> info.packageName to repo }
        val scanned = withContext(Dispatchers.IO) { InstalledApps.scanLauncher(ctx) }
        val now = System.currentTimeMillis()
        var added = 0
        var updated = 0
        var next = emptyList<InstalledAppEntry>()
        _state.update { s ->
            val scannedByPkg = scanned.associateBy { it.packageName }
            val existingPkgs = s.apps.map { it.packageName }.toSet()
            val kept = s.apps.map { e ->
                val d = scannedByPkg[e.packageName]
                if (d == null) e else {
                    val ne = e.copy(
                        label = d.label.ifBlank { e.label },
                        versionName = d.versionName,
                        versionCode = d.versionCode,
                        signerSha256 = d.signerSha256 ?: e.signerSha256,
                        signerCount = d.signerCount.coerceAtLeast(1),
                        repoFullName = e.repoFullName ?: apkRepo[e.packageName],
                        installed = true,
                        verifiedAt = now,
                    )
                    if (ne != e) updated++
                    ne
                }
            }
            val addedRows = scanned.filterNot { it.packageName in existingPkgs }.map { d ->
                added++
                InstalledAppEntry(
                    packageName = d.packageName,
                    label = d.label.ifBlank { d.packageName },
                    versionName = d.versionName,
                    versionCode = d.versionCode,
                    signerSha256 = d.signerSha256,
                    signerCount = d.signerCount.coerceAtLeast(1),
                    repoFullName = apkRepo[d.packageName],
                    source = "scan",
                    installed = true,
                    addedAt = now,
                    verifiedAt = now,
                )
            }
            next = (kept + addedRows).sortedBy { it.label.lowercase() }
            s.copy(apps = next, appsScanning = false)
        }
        persistAppRegistry(next)
        emit("桌面应用扫描完成：新登记 $added 个，更新 $updated 个")
    }
}

/** 仓库页应用详情卡片里的「登记到应用管理」。 */
internal fun MainViewModel.registerRepoApp(fullName: String, info: ApkInfo) {
    val ctx = getApplication<android.app.Application>()
    viewModelScope.launch {
        val device = withContext(Dispatchers.IO) { InstalledApps.lookup(ctx, info.packageName) }
        upsertAppEntry(
            packageName = info.packageName,
            source = "repo",
            info = info,
            device = device,
            repoFullName = fullName,
            installStatus = device != null,
        )
        emit("已登记到应用管理：${info.label?.takeIf { it.isNotBlank() } ?: info.packageName}")
    }
}

/** 文件页安装前登记来源与候选信息；已安装的旧版本字段不会被候选版本覆盖。 */
internal suspend fun MainViewModel.registerInstallCandidate(path: String, info: ApkInfo) {
    val ctx = getApplication<android.app.Application>()
    val device = withContext(Dispatchers.IO) { InstalledApps.lookup(ctx, info.packageName) }
    val repo = repoOfApkFile(path)
    upsertAppEntry(
        packageName = info.packageName,
        source = "mirrorhub",
        info = info,
        device = device,
        path = path,
        repoFullName = repo,
        installStatus = if (device != null) true else null,
    )
}

/** 手动或启动时检查登记应用的 GitHub Release；只查已安装且关联仓库的条目。 */
internal fun MainViewModel.checkAppUpdates(manual: Boolean = true) {
    val s = _state.value
    if (s.appsChecking) {
        if (manual) emit("正在检查更新，稍等")
        return
    }
    val entries = s.apps.filter { it.installed == true && !it.repoFullName.isNullOrBlank() }
    if (entries.isEmpty()) {
        if (manual) emit("没有可检查的应用：先登记并关联 GitHub 仓库")
        return
    }
    _state.update { cur ->
        cur.copy(appsChecking = true, appUpdates = cur.appUpdates + entries.associate { e ->
            e.packageName to (cur.appUpdates[e.packageName] ?: AppUpdateUi(e.packageName)).copy(checking = true, error = null)
        })
    }
    viewModelScope.launch {
        val now = System.currentTimeMillis()
        val results = withContext(Dispatchers.IO) {
            val ep = endpoints
            val tok = token()
            entries.map { e ->
                val full = e.repoFullName.orEmpty()
                val owner = full.substringBefore('/', "")
                val repo = full.substringAfter('/', "")
                val result = if (owner.isBlank() || repo.isBlank()) {
                    Result.failure<AppUpdatePolicy.UpdateCandidate?>(IllegalArgumentException("仓库名格式不对"))
                } else if (RepoAccessPolicy.isBlocked(owner, repo)) {
                    Result.failure<AppUpdatePolicy.UpdateCandidate?>(IllegalArgumentException(RepoAccessPolicy.BLOCKED_MESSAGE))
                } else {
                    runCatching {
                        val batch = GitHubApi.releasesBatch(
                            owner, repo, ep, tok,
                            startPage = 1, maxPages = 1, perPage = 20,
                        )
                        if (batch.failed && batch.items.isEmpty()) {
                            throw IllegalStateException("没拉到 Release 列表")
                        }
                        val versions = GitHubApi.versionEntries(owner, repo, batch.items, emptyList())
                        AppUpdatePolicy.pickCandidate(versions, _state.value.deviceAbis, e.packageName)
                    }
                }
                e.packageName to result
            }.toMap()
        }
        _state.update { cur ->
            val map = cur.appUpdates.toMutableMap()
            val appsByPkg = cur.apps.associateBy { it.packageName }
            results.forEach { (pkg, result) ->
                val entry = appsByPkg[pkg] ?: return@forEach
                val previous = map[pkg]
                map[pkg] = result.fold(
                    onSuccess = { cand ->
                        if (cand == null) {
                            AppUpdateUi(
                                packageName = pkg,
                                lastCheckedAt = now,
                                message = "仓库还没有带 APK 的正式 Release，或没有匹配本机架构的资产",
                            )
                        } else {
                            val skipped = AppUpdatePolicy.isSkipped(cand.tag, entry.skippedTag)
                            val has = AppUpdatePolicy.isUpdateAvailable(cand.tag, entry.versionName, entry.skippedTag)
                            val sameVerified = previous?.verifiedPath?.let { File(it).isFile } == true &&
                                previous.candidate?.tag == cand.tag
                            AppUpdateUi(
                                packageName = pkg,
                                candidate = cand,
                                hasUpdate = has,
                                skipped = skipped,
                                lastCheckedAt = now,
                                message = when {
                                    skipped -> "已跳过 ${cand.tag}"
                                    has -> "发现新版本 ${cand.tag}"
                                    else -> "已是最新版本（${cand.tag}）"
                                },
                                verifiedPath = if (sameVerified) previous?.verifiedPath else null,
                                verifiedNote = if (sameVerified) previous?.verifiedNote else null,
                            )
                        }
                    },
                    onFailure = { e ->
                        AppUpdateUi(
                            packageName = pkg,
                            lastCheckedAt = now,
                            error = "检查失败：${e.message ?: e.javaClass.simpleName}",
                        )
                    },
                )
            }
            cur.copy(appUpdates = map, appsChecking = false, appsLastCheckedAt = now)
        }
        prefs().edit().putLong(KEY_APP_UPDATE_LAST_CHECK, now).apply()
        if (manual) {
            val cur = _state.value
            val count = cur.appUpdates.values.count { u ->
                u.hasUpdate && cur.apps.any { it.packageName == u.packageName && it.installed == true }
            }
            emit(if (count > 0) "发现 $count 个可更新应用" else "已检查 ${entries.size} 个应用，没有发现可更新版本")
        }
    }
}

internal fun MainViewModel.maybeAutoCheckAppUpdates() {
    val s = _state.value
    if (s.appsChecking) return
    if (s.apps.none { it.installed == true && !it.repoFullName.isNullOrBlank() }) return
    if (!UpdatePolicy.shouldAutoCheck(s.appsLastCheckedAt, System.currentTimeMillis())) return
    checkAppUpdates(manual = false)
}

internal fun MainViewModel.downloadAppUpdate(packageName: String) {
    val s = _state.value
    val entry = s.apps.firstOrNull { it.packageName == packageName }
    if (entry == null || entry.installed != true) {
        emit("确认应用已安装后才能下载更新", true)
        return
    }
    if (RepoAccessPolicy.isBlockedFullName(entry.repoFullName.orEmpty())) {
        emit(RepoAccessPolicy.BLOCKED_MESSAGE, true)
        return
    }
    val update = s.appUpdates[packageName]
    val cand = update?.candidate
    if (cand == null || !update.hasUpdate) {
        emit("这个应用没有可用更新", true)
        return
    }
    if (s.downloadQueue.any { it.appUpdatePackage == packageName }) {
        emit("这个应用的更新包已在下载队列里", true)
        return
    }
    _state.update { cur ->
        cur.copy(appUpdates = cur.appUpdates + (packageName to update.copy(
            error = null,
            verifiedPath = null,
            verifiedNote = null,
            message = "更新包已加入下载队列",
        )))
    }
    startDownload(
        link = cand.downloadUrl,
        fileName = cand.assetName.ifBlank { "$packageName-${cand.tag}.apk" },
        expectedSha256 = cand.digest,
        expectedBytes = cand.assetSize.takeIf { it > 0L },
        kind = KIND_GITHUB,
        appUpdatePackage = packageName,
    )
}

/** 下载完成后先校验候选 APK 的包名、versionCode、签名连续性、ABI 与最低 API，通过才交给系统安装器。 */
internal suspend fun MainViewModel.handleAppUpdateDownloaded(packageName: String, file: File, digestChecked: Boolean) {
    val state = _state.value
    val entry = state.apps.firstOrNull { it.packageName == packageName }
    if (entry == null) {
        emit("更新校验失败：应用登记已不存在", true)
        return
    }
    val inspection = withContext(Dispatchers.IO) { ApkInspector.inspect(file) }
    val info = inspection.info
    if (info == null) {
        val error = inspection.error ?: "解析 APK 失败"
        setAppUpdateError(packageName, "更新校验失败：$error")
        emit("更新校验失败：$error；未拉起安装器", true)
        return
    }
    val check = AppUpdatePolicy.verifyCandidate(
        InstalledAppIdentity(entry.packageName, entry.versionCode, entry.versionName, entry.signerSha256, entry.signerCount),
        info,
        state.androidApi.takeIf { it > 0 },
        state.deviceAbis,
    )
    if (!check.ok) {
        setAppUpdateError(packageName, "更新校验失败：${check.message}")
        emit("更新校验失败：${check.message}；未拉起安装器", true)
        return
    }
    val note = buildString {
        append(check.message)
        append(if (digestChecked) "，发布摘要已核对" else "，源站未提供发布摘要")
    }
    _state.update { cur ->
        val old = cur.appUpdates[packageName] ?: AppUpdateUi(packageName)
        cur.copy(appUpdates = cur.appUpdates + (packageName to old.copy(
            error = null,
            message = "候选 APK 校验通过",
            verifiedPath = file.absolutePath,
            verifiedNote = note,
        )))
    }
    val opened = FileOpener.installApk(getApplication(), file)
    emit(
        if (opened) "更新包校验通过，已交给系统安装器" else "更新包校验通过，可点「用系统安装器安装」",
        !opened,
    )
}

internal fun MainViewModel.installVerifiedApp(packageName: String) {
    val path = _state.value.appUpdates[packageName]?.verifiedPath ?: return
    val file = File(path)
    if (!file.isFile) {
        setAppUpdateError(packageName, "更新包已不在，请重新检查更新")
        return
    }
    viewModelScope.launch {
        val s = _state.value
        val entry = s.apps.firstOrNull { it.packageName == packageName }
        if (entry == null) {
            emit("应用登记已不存在", true)
            return@launch
        }
        val inspection = withContext(Dispatchers.IO) { ApkInspector.inspect(file) }
        val info = inspection.info
        val check = if (info == null) {
            AppUpdateCheck(false, inspection.error ?: "解析 APK 失败")
        } else {
            AppUpdatePolicy.verifyCandidate(
                InstalledAppIdentity(entry.packageName, entry.versionCode, entry.versionName, entry.signerSha256, entry.signerCount),
                info,
                s.androidApi.takeIf { it > 0 },
                s.deviceAbis,
            )
        }
        if (!check.ok) {
            setAppUpdateError(packageName, "更新校验失败：${check.message}")
            emit("更新校验失败：${check.message}；未拉起安装器", true)
            return@launch
        }
        val opened = FileOpener.installApk(getApplication(), file)
        emit(
            if (opened) "已交给系统安装器" else "没有可用的系统安装器",
            !opened,
        )
    }
}

internal fun MainViewModel.skipAppUpdate(packageName: String) {
    val update = _state.value.appUpdates[packageName] ?: return
    val tag = update.candidate?.tag ?: return
    val next = _state.value.apps.map { e ->
        if (e.packageName == packageName) e.copy(skippedTag = tag) else e
    }
    _state.update { cur ->
        cur.copy(
            apps = next,
            appUpdates = cur.appUpdates + (packageName to update.copy(
                hasUpdate = false,
                skipped = true,
                message = "已跳过 $tag",
            )),
        )
    }
    persistAppRegistry(next)
    emit("已跳过 $tag；有新版本时会再提示")
}

internal fun MainViewModel.unskipAppUpdate(packageName: String) {
    val entry = _state.value.apps.firstOrNull { it.packageName == packageName } ?: return
    val update = _state.value.appUpdates[packageName]
    val next = _state.value.apps.map { e ->
        if (e.packageName == packageName) e.copy(skippedTag = null) else e
    }
    _state.update { cur ->
        val old = cur.appUpdates[packageName]
        val updated = if (old != null && old.candidate != null) {
            val cand = old.candidate
            val has = AppUpdatePolicy.isUpdateAvailable(cand.tag, entry.versionName, null)
            old.copy(
                hasUpdate = has,
                skipped = false,
                message = if (has) "发现新版本 ${cand.tag}" else "已是最新版本（${cand.tag}）",
            )
        } else update
        cur.copy(apps = next, appUpdates = if (updated == null) cur.appUpdates else cur.appUpdates + (packageName to updated))
    }
    persistAppRegistry(next)
    emit("已取消跳过 ${update?.candidate?.tag ?: ""}".trim())
}

internal fun MainViewModel.removeAppEntry(packageName: String) {
    val next = _state.value.apps.filterNot { it.packageName == packageName }
    val label = _state.value.apps.firstOrNull { it.packageName == packageName }?.label ?: packageName
    _state.update { cur ->
        cur.copy(apps = next, appUpdates = cur.appUpdates - packageName)
    }
    persistAppRegistry(next)
    emit("已移除登记：$label（不会卸载已安装应用）")
}

private fun MainViewModel.setAppUpdateError(packageName: String, message: String) {
    _state.update { cur ->
        val old = cur.appUpdates[packageName] ?: AppUpdateUi(packageName)
        cur.copy(appUpdates = cur.appUpdates + (packageName to old.copy(
            error = message,
            verifiedPath = null,
            verifiedNote = null,
            message = null,
        )))
    }
}

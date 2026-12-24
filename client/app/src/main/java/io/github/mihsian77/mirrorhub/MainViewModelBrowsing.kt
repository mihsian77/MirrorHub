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

internal fun MainViewModel.openAuthor(name: String) {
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

internal fun MainViewModel.closeAuthor() {
    _state.update { it.copy(authorView = null, authorOnTop = false) }
}

internal fun MainViewModel.setAuthorKind(kind: String) {
    _state.update { it.copy(authorKind = kind) }
}

/** 项目仓库页：拉仓库信息、Release（带资产）和 tag，合成一张完整版本表。 */
internal fun MainViewModel.openRepo(fullName: String) {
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
internal suspend fun MainViewModel.fillTagDates(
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

internal fun MainViewModel.applyTagDates(fullName: String, dates: Map<String, String>) {
    if (dates.isEmpty()) return
    _state.update { s ->
        val view = s.repoView?.takeIf { it.fullName == fullName } ?: return@update s
        s.copy(repoView = view.copy(versions = GitHubApi.withTagDates(view.versions, dates)))
    }
}

internal fun MainViewModel.onRepoQueryChange(value: String) {
    _state.update { it.copy(repoQuery = value) }
}

internal fun MainViewModel.setRepoKind(kind: String) {
    _state.update { it.copy(repoKind = kind) }
}

internal fun MainViewModel.setRepoAssetPlatform(platform: String?) {
    _state.update { it.copy(repoAssetPlatform = platform) }
}

internal fun MainViewModel.retryRepo() {
    _state.value.repoView?.fullName?.let { openRepo(it) }
}

internal fun MainViewModel.closeRepo() {
    _state.update { it.copy(repoView = null, authorOnTop = false) }
}

/** 翻译用户点开的公开英文文本；结果落盘缓存，下次打开不重复发请求 */
internal fun MainViewModel.translate(text: String) {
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

internal fun MainViewModel.loadTranslationCache() {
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

internal fun MainViewModel.persistTranslationCache(map: Map<String, String>) {
    val o = JSONObject()
    map.forEach { (k, v) -> o.put(k, v) }
    prefs().edit().putString(KEY_TRANSLATIONS, o.toString()).apply()
}

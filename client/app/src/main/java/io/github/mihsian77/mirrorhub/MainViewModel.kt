package io.github.mihsian77.mirrorhub

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

const val TAB_HOME = 0
const val TAB_DOWNLOADS = 1
const val TAB_FAVORITES = 2
const val TAB_NODES = 3

data class NodeRow(
    val id: String,
    val url: String,
    val urlTemplate: String? = null,
    val latencyMs: Int? = null,
    val ok: Boolean? = null,
    val error: String? = null,
)

data class HistoryRow(
    val title: String,
    val url: String,
    val file: String,
    val bytes: Long,
    val nodeId: String?,
    val at: Long,
)

data class AuthorView(
    val name: String,
    val loading: Boolean = false,
    val repos: List<GitHubApi.RepoItem> = emptyList(),
    val error: String? = null,
)

data class UiState(
    val tab: Int = TAB_HOME,
    val input: String = "",
    val nodes: List<NodeRow> = emptyList(),
    val probing: Boolean = false,
    val downloading: Boolean = false,
    val progressBytes: Long = 0,
    val lastMessage: String? = null,
    val error: String? = null,
    val history: List<HistoryRow> = emptyList(),
    val favInput: String = "",
    val favorites: List<Favorite> = emptyList(),
    val favChecking: Boolean = false,
    val favMessage: String? = null,
    val tokenInput: String = "",
    val tokenSaved: Boolean = false,
    val authorView: AuthorView? = null,
)

private const val PREFS = "mirrorhub"
private const val KEY_HISTORY = "history"
private const val MAX_HISTORY = 50
private const val KEY_FAVORITES = "favorites"
private const val KEY_TOKEN = "github_token"

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    private var endpoints: List<GitHubApi.ApiEndpoint> = emptyList()

    init {
        loadEndpoints()
        loadBootstrap()
        loadHistory()
        loadFavorites()
        loadToken()
    }

    fun selectTab(tab: Int) {
        _state.update { it.copy(tab = tab, authorView = null, lastMessage = null) }
    }

    private fun loadEndpoints() {
        viewModelScope.launch {
            endpoints = withContext(Dispatchers.IO) {
                runCatching {
                    val text = getApplication<Application>().assets
                        .open("mirrors.json").bufferedReader().use { it.readText() }
                    GitHubApi.endpointsFromMirrorsJson(text)
                }.getOrDefault(emptyList())
            }
        }
    }

    fun onInputChange(value: String) {
        _state.update { it.copy(input = value, error = null) }
    }

    private fun loadBootstrap() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val text = getApplication<Application>().assets
                    .open("bootstrap.json").bufferedReader().use { it.readText() }
                BootstrapLoader.parse(text)
            }
            val rows = BootstrapLoader.probeOrder(loaded.nodes).map {
                NodeRow(it.id, it.url, it.urlTemplate, it.latencyMs)
            }
            _state.update { it.copy(nodes = rows) }
        }
    }

    private fun candidates(): List<Candidate> =
        _state.value.nodes.map { Candidate(it.id, it.url, it.urlTemplate, it.latencyMs, listOf("raw")) }

    fun probe() {
        if (_state.value.probing) return
        viewModelScope.launch {
            _state.update { it.copy(probing = true, error = null) }
            try {
                val results = Prober.probeAll(candidates())
                val byId = results.associateBy { it.id }
                val rows = _state.value.nodes.map { row ->
                    val r = byId[row.id]
                    row.copy(latencyMs = r?.latencyMs?.toInt() ?: row.latencyMs, ok = r?.ok, error = r?.error)
                }
                _state.update { it.copy(nodes = rows, probing = false) }
            } catch (e: Exception) {
                _state.update { it.copy(probing = false, error = "测速失败: ${e.message}") }
            }
        }
    }

    fun download() {
        val s = _state.value
        if (s.downloading) return
        if (s.input.isBlank()) {
            _state.update { it.copy(error = "先粘贴一个 GitHub 链接") }
            return
        }
        val target = try {
            GitHubUrl.parse(s.input)
        } catch (e: Exception) {
            _state.update { it.copy(error = "链接解析失败: ${e.message}") }
            return
        }
        if (target.kind == GitHubUrl.Kind.UNKNOWN) {
            _state.update { it.copy(error = "认不出这个地址，支持 Release、raw、blob 和仓库地址") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(downloading = true, progressBytes = 0, error = null, lastMessage = null) }
            try {
                val outDir = File(getApplication<Application>().getExternalFilesDir(null), "downloads")
                outDir.mkdirs()
                val fileName = target.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: "${target.repo}-${target.ref ?: "file"}"
                val outFile = File(outDir, fileName)

                var lastUpdate = 0L
                val result = withContext(Dispatchers.IO) {
                    Downloader.download(
                        target, candidates(), outFile,
                        onProgress = { bytes ->
                            if (bytes - lastUpdate >= 512 * 1024) {
                                lastUpdate = bytes
                                _state.update { it.copy(progressBytes = bytes) }
                            }
                        },
                    )
                }
                if (result.ok) {
                    addHistory(
                        HistoryRow(
                            title = fileName,
                            url = s.input,
                            file = result.file.absolutePath,
                            bytes = result.bytes,
                            nodeId = result.nodeId,
                            at = System.currentTimeMillis(),
                        )
                    )
                    _state.update {
                        it.copy(
                            downloading = false,
                            progressBytes = result.bytes,
                            lastMessage = "下载完成：$fileName",
                            tab = TAB_DOWNLOADS,
                        )
                    }
                } else {
                    _state.update { it.copy(downloading = false, error = "下载失败：${result.error}") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(downloading = false, error = "下载失败：${e.message}") }
            }
        }
    }

    fun openFile(path: String) {
        val file = File(path)
        if (!file.exists()) {
            _state.update { it.copy(lastMessage = "文件不在了，可能被清理掉了") }
            return
        }
        val ok = FileOpener.open(getApplication(), file)
        _state.update { it.copy(lastMessage = if (ok) null else "没有能打开这种文件的应用，可以试试分享") }
    }

    fun shareFile(path: String) {
        val file = File(path)
        if (!file.exists()) {
            _state.update { it.copy(lastMessage = "文件不在了，可能被清理掉了") }
            return
        }
        if (!FileOpener.share(getApplication(), file)) {
            _state.update { it.copy(lastMessage = "分享失败") }
        }
    }

    fun openAuthor(name: String) {
        _state.update { it.copy(authorView = AuthorView(name = name, loading = true)) }
        viewModelScope.launch {
            val repos = withContext(Dispatchers.IO) {
                GitHubApi.ownerRepos(name, endpoints, token())
            }
            val error = if (repos.isEmpty()) "没拉到仓库列表，节点和直连都没成功" else null
            _state.update { it.copy(authorView = AuthorView(name, false, repos, error)) }
        }
    }

    fun closeAuthor() {
        _state.update { it.copy(authorView = null) }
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
                        )
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        _state.update { it.copy(history = rows) }
    }

    private fun token(): String? = prefs().getString(KEY_TOKEN, null)

    private fun loadToken() {
        _state.update { it.copy(tokenSaved = !token().isNullOrBlank()) }
    }

    fun onTokenInputChange(value: String) {
        _state.update { it.copy(tokenInput = value) }
    }

    fun saveToken() {
        val v = _state.value.tokenInput.trim()
        if (v.isEmpty()) {
            prefs().edit().remove(KEY_TOKEN).apply()
            _state.update { it.copy(tokenSaved = false, tokenInput = "", favMessage = "已清掉 token") }
        } else {
            prefs().edit().putString(KEY_TOKEN, v).apply()
            _state.update { it.copy(tokenSaved = true, tokenInput = "", favMessage = "token 已存下，之后请求会带上") }
        }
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

    fun refreshFavorites() {
        if (_state.value.favChecking) return
        viewModelScope.launch {
            _state.update { it.copy(favChecking = true, favMessage = null) }
            val snapshot = _state.value.favorites
            val updated = withContext(Dispatchers.IO) { snapshot.map { checkOne(it) } }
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
            return fav.copy(error = "没拉到仓库列表，节点和直连都没成功", checkedAt = now)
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
            return fav.copy(error = "没拿到 tag，可能项目没打过 tag，或者节点都失败了", checkedAt = now)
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
        val rows = (listOf(row) + _state.value.history).take(MAX_HISTORY)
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
                }
            )
        }
        prefs().edit().putString(KEY_HISTORY, arr.toString()).apply()
        _state.update { it.copy(history = rows) }
    }
}

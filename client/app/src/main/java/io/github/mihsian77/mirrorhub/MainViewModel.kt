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

data class UiState(
    val input: String = "",
    val nodes: List<NodeRow> = emptyList(),
    val probing: Boolean = false,
    val probeDone: Boolean = false,
    val downloading: Boolean = false,
    val progressBytes: Long = 0,
    val lastMessage: String? = null,
    val error: String? = null,
    val history: List<HistoryRow> = emptyList(),
)

private const val PREFS = "mirrorhub"
private const val KEY_HISTORY = "history"
private const val MAX_HISTORY = 20

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    init {
        loadBootstrap()
        loadHistory()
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
            _state.update { it.copy(probing = true, probeDone = false, error = null) }
            try {
                val results = Prober.probeAll(candidates())
                val byId = results.associateBy { it.id }
                val rows = _state.value.nodes.map { row ->
                    val r = byId[row.id]
                    row.copy(latencyMs = r?.latencyMs?.toInt() ?: row.latencyMs, ok = r?.ok, error = r?.error)
                }
                _state.update { it.copy(nodes = rows, probing = false, probeDone = true) }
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
                    _state.update {
                        it.copy(
                            downloading = false,
                            progressBytes = result.bytes,
                            lastMessage = "已保存到 ${result.file.absolutePath}",
                        )
                    }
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
                } else {
                    _state.update { it.copy(downloading = false, error = "下载失败: ${result.error}") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(downloading = false, error = "下载失败: ${e.message}") }
            }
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
                        )
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        _state.update { it.copy(history = rows) }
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

package com.mirrorhub.android

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 本地 APK 检查：只读应用私有目录里的文件，结果按来源仓库缓存供仓库页回填。 */
internal const val MAX_APK_CACHE = 40

internal fun MainViewModel.inspectApk(path: String) {
    val file = File(path)
    if (!file.isFile || !file.name.lowercase().endsWith(".apk")) {
        emit("不是可读取的 APK 文件", true)
        return
    }
    val repo = repoOfApkFile(path)
    _state.update {
        it.copy(
            apkInspect = ApkInspectUi(
                path = path,
                fileName = file.name,
                loading = true,
                repoFullName = repo,
            )
        )
    }
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { ApkInspector.inspect(file) }
        _state.update { s ->
            val current = s.apkInspect
            if (current == null || current.path != path) return@update s
            val next = current.copy(loading = false, info = result.info, error = result.error)
            val info = result.info
            val key = current.repoFullName
            if (info != null && key != null) {
                val merged = s.apkCache + (key to info.copy(fileName = file.name))
                val cache = if (merged.size > MAX_APK_CACHE) {
                    merged.entries.toList().takeLast(MAX_APK_CACHE).associate { it.key to it.value }
                } else merged
                saveApkCache(cache)
                s.copy(apkInspect = next, apkCache = cache)
            } else {
                s.copy(apkInspect = next)
            }
        }
    }
}

internal fun MainViewModel.closeApkInspect() {
    _state.update { it.copy(apkInspect = null) }
}

/** 从下载记录里找这个文件对应的 GitHub 仓库，用来把 APK 身份信息回填到仓库页。 */
internal fun MainViewModel.repoOfApkFile(path: String): String? {
    val url = _state.value.history.firstOrNull { it.ok && it.file == path }?.url ?: return null
    val parsed = GitHubUrl.parse(url)
    if (parsed.kind != GitHubUrl.Kind.RELEASE) return null
    if (parsed.owner.isBlank() || parsed.repo.isBlank()) return null
    return "${parsed.owner}/${parsed.repo}"
}

internal fun encodeApkCache(cache: Map<String, ApkInfo>): String {
    val root = JSONObject()
    cache.forEach { (key, info) ->
        root.put(
            key,
            JSONObject().apply {
                put("package_name", info.packageName)
                putNullable("version_name", info.versionName)
                putNullable("version_code", info.versionCode)
                putNullable("min_sdk", info.minSdk)
                putNullable("target_sdk", info.targetSdk)
                put("permissions", JSONArray(info.permissions))
                putNullable("label", info.label)
                putNullable("icon", info.icon)
                putNullable("signer_sha256", info.signerSha256)
                put("signer_count", info.signerCount)
                put("signature_schemes", JSONArray(info.signatureSchemes))
                put("native_abis", JSONArray(info.nativeAbis))
                put("size_bytes", info.sizeBytes)
                put("file_name", info.fileName)
            },
        )
    }
    return root.toString()
}

internal fun decodeApkCache(raw: String): Map<String, ApkInfo>? {
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    val out = LinkedHashMap<String, ApkInfo>()
    root.keys().forEach { key ->
        val o = root.optJSONObject(key) ?: return@forEach
        val info = runCatching { apkInfoFromJson(o) }.getOrNull() ?: return@forEach
        out[key] = info
    }
    return out
}

private fun apkInfoFromJson(o: JSONObject): ApkInfo? {
    val pkg = o.optString("package_name", "").takeIf { it.isNotBlank() } ?: return null
    return ApkInfo(
        packageName = pkg,
        versionCode = (o.opt("version_code") as? Number)?.toLong(),
        versionName = o.nullableString("version_name"),
        minSdk = (o.opt("min_sdk") as? Number)?.toInt(),
        targetSdk = (o.opt("target_sdk") as? Number)?.toInt(),
        permissions = o.optJSONArray("permissions").strings(),
        label = o.nullableString("label"),
        icon = o.nullableString("icon"),
        signerSha256 = o.nullableString("signer_sha256"),
        signerCount = (o.opt("signer_count") as? Number)?.toInt() ?: 0,
        signatureSchemes = o.optJSONArray("signature_schemes").strings(),
        nativeAbis = o.optJSONArray("native_abis").strings(),
        sizeBytes = (o.opt("size_bytes") as? Number)?.toLong() ?: 0L,
        fileName = o.optString("file_name", ""),
    )
}

private fun JSONObject.putNullable(key: String, value: Any?) {
    put(key, value ?: JSONObject.NULL)
}

private fun JSONObject.nullableString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key, "").takeIf { it.isNotBlank() && it != "null" }
}

private fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { index ->
        optString(index, "").takeIf { it.isNotBlank() }
    }
}
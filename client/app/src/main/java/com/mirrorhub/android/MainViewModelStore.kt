package com.mirrorhub.android

import kotlinx.coroutines.flow.update

internal const val KEY_COLLECTIONS = "collections"

/** 本地合集的读写与增删改；数据只写 SharedPreferences，不联网、不上传。 */
internal fun MainViewModel.loadCollections() {
    val raw = prefs().getString(KEY_COLLECTIONS, null) ?: return
    val decoded = CollectionCodec.decode(raw)
    if (decoded.ok) {
        _state.update { it.copy(collections = decoded.collections) }
    }
}

internal fun MainViewModel.saveCollections(list: List<LocalCollection>) {
    prefs().edit().putString(KEY_COLLECTIONS, CollectionCodec.encode(list)).apply()
}

fun MainViewModel.openCollections() {
    _state.update { it.copy(collectionsOpen = true) }
}

fun MainViewModel.closeCollections() {
    _state.update { it.copy(collectionsOpen = false) }
}

/** 返回 null 表示成功，否则是直接给对话框显示的校验错误。 */
fun MainViewModel.createCollection(name: String): String? {
    val trimmed = name.trim()
    val current = _state.value.collections
    val error = when {
        trimmed.isEmpty() -> "合集名称不能为空"
        trimmed.length > CollectionCodec.MAX_NAME_LENGTH ->
            "合集名称最多 ${CollectionCodec.MAX_NAME_LENGTH} 个字"
        current.size >= CollectionCodec.MAX_COLLECTIONS ->
            "最多保存 ${CollectionCodec.MAX_COLLECTIONS} 个合集"
        current.any { it.name.equals(trimmed, ignoreCase = true) } -> "已经有同名合集：$trimmed"
        else -> null
    }
    if (error != null) return error
    val ids = current.map { it.id }.toSet()
    val base = "c" + System.currentTimeMillis().toString(36)
    var id = base
    var suffix = 2
    while (id in ids) {
        id = "$base-$suffix"
        suffix++
    }
    val list = current + LocalCollection(id = id, name = trimmed, apps = emptyList())
    saveCollections(list)
    _state.update { it.copy(collections = list) }
    emit("已创建合集「$trimmed」")
    return null
}

fun MainViewModel.renameCollection(id: String, name: String): String? {
    val current = _state.value.collections
    val target = current.firstOrNull { it.id == id } ?: return "合集不存在，可能在别处已删除"
    val trimmed = name.trim()
    val error = when {
        trimmed.isEmpty() -> "合集名称不能为空"
        trimmed.length > CollectionCodec.MAX_NAME_LENGTH ->
            "合集名称最多 ${CollectionCodec.MAX_NAME_LENGTH} 个字"
        current.any { it.id != id && it.name.equals(trimmed, ignoreCase = true) } ->
            "已经有同名合集：$trimmed"
        trimmed == target.name -> "名称没有变化"
        else -> null
    }
    if (error != null) return error
    val list = current.map { if (it.id == id) it.copy(name = trimmed) else it }
    saveCollections(list)
    _state.update { it.copy(collections = list) }
    emit("已重命名为「$trimmed」")
    return null
}

fun MainViewModel.deleteCollection(id: String) {
    val current = _state.value.collections
    val target = current.firstOrNull { it.id == id } ?: return
    val list = current.filterNot { it.id == id }
    saveCollections(list)
    _state.update { it.copy(collections = list) }
    emit("已删除合集「${target.name}」")
}

fun MainViewModel.addAppToCollection(id: String, rawRepo: String): String? {
    val current = _state.value.collections
    val target = current.firstOrNull { it.id == id } ?: return "合集不存在，可能在别处已删除"
    val repo = CollectionCodec.parseRepo(rawRepo)
        ?: return "认不出仓库地址：填 owner/repo 或 GitHub 仓库链接"
    if (target.apps.any { it.equals(repo, ignoreCase = true) }) {
        return "「${target.name}」里已经有 $repo"
    }
    if (target.apps.size >= CollectionCodec.MAX_APPS_PER_COLLECTION) {
        return "合集最多保存 ${CollectionCodec.MAX_APPS_PER_COLLECTION} 个仓库"
    }
    val updated = target.copy(apps = target.apps + repo)
    val list = current.map { if (it.id == id) updated else it }
    saveCollections(list)
    _state.update { it.copy(collections = list) }
    emit("已把 $repo 添加到「${target.name}」")
    return null
}

fun MainViewModel.removeAppFromCollection(id: String, fullName: String) {
    val current = _state.value.collections
    val target = current.firstOrNull { it.id == id } ?: return
    val remaining = target.apps.filterNot { it.equals(fullName, ignoreCase = true) }
    if (remaining.size == target.apps.size) return
    val updated = target.copy(apps = remaining)
    val list = current.map { if (it.id == id) updated else it }
    saveCollections(list)
    _state.update { it.copy(collections = list) }
    emit("已从「${target.name}」移除 $fullName")
}

fun MainViewModel.collectionsJson(): String = CollectionCodec.encode(_state.value.collections)

/** 导入按导出格式整体替换本机合集；校验失败时保持原数据不变，返回错误文案。 */
fun MainViewModel.importCollections(raw: String): String? {
    val decoded = CollectionCodec.decode(raw)
    if (!decoded.ok) return decoded.error ?: "合集 JSON 无效"
    saveCollections(decoded.collections)
    _state.update { it.copy(collections = decoded.collections) }
    emit("已导入 ${decoded.collections.size} 个合集（替换本机原有合集）")
    return null
}
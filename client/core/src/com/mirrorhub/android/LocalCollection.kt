package com.mirrorhub.android

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 本地合集：只保存仓库 owner/repo 文本，不保存 token、不自动上传。 */
data class LocalCollection(
    val id: String,
    val name: String,
    val apps: List<String>,
)

data class CollectionDecodeResult(
    val collections: List<LocalCollection> = emptyList(),
    val error: String? = null,
) {
    val ok: Boolean get() = error == null
}

/** 本地合集 JSON 导入导出（schema 1）。所有校验都在落盘前完成，失败不改现有合集。 */
object CollectionCodec {
    const val MAX_COLLECTIONS = 50
    const val MAX_APPS_PER_COLLECTION = 100
    const val MAX_NAME_LENGTH = 40
    const val MAX_JSON_CHARS = 256 * 1024

    private val pretty = Json { prettyPrint = true }
    private val idPattern = Regex("[A-Za-z0-9_-]{1,64}")
    private val ownerPattern = Regex("[A-Za-z0-9-]{1,39}")
    private val repoPattern = Regex("[A-Za-z0-9_.-]{1,100}")

    fun encode(collections: List<LocalCollection>): String {
        val root = JsonObject(
            mapOf(
                "schema" to JsonPrimitive(1),
                "collections" to JsonArray(
                    collections.map { c ->
                        JsonObject(
                            mapOf(
                                "id" to JsonPrimitive(c.id),
                                "name" to JsonPrimitive(c.name),
                                "apps" to JsonArray(c.apps.map { JsonPrimitive(it) }),
                            )
                        )
                    }
                ),
            )
        )
        return pretty.encodeToString(JsonElement.serializer(), root)
    }

    fun decode(raw: String): CollectionDecodeResult {
        if (raw.isBlank()) return CollectionDecodeResult(error = "请粘贴合集 JSON")
        if (raw.length > MAX_JSON_CHARS) {
            return CollectionDecodeResult(error = "合集 JSON 太长（上限 ${MAX_JSON_CHARS / 1024} KB）")
        }
        val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
            ?: return CollectionDecodeResult(error = "JSON 解析失败：顶层需要是对象")
        root["schema"]?.let { el ->
            val version = (el as? JsonPrimitive)?.content?.toIntOrNull()
            if (version != 1) {
                return CollectionDecodeResult(error = "不支持的合集格式版本，当前只支持 schema 1")
            }
        }
        val arr = root["collections"] as? JsonArray
            ?: return CollectionDecodeResult(error = "缺少 collections 数组")
        if (arr.size > MAX_COLLECTIONS) {
            return CollectionDecodeResult(error = "合集数量超过上限（最多 $MAX_COLLECTIONS 个）")
        }
        val out = ArrayList<LocalCollection>()
        val names = HashSet<String>()
        val ids = HashSet<String>()
        arr.forEachIndexed { index, element ->
            val obj = element as? JsonObject
                ?: return CollectionDecodeResult(error = "第 ${index + 1} 个合集不是对象")
            val name = (obj["name"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
                ?.trim()
                .orEmpty()
            if (name.isEmpty()) {
                return CollectionDecodeResult(error = "第 ${index + 1} 个合集缺少名称")
            }
            if (name.length > MAX_NAME_LENGTH) {
                return CollectionDecodeResult(error = "合集名称太长（最多 $MAX_NAME_LENGTH 个字）：$name")
            }
            if (!names.add(name.lowercase())) {
                return CollectionDecodeResult(error = "合集名称重复：$name")
            }
            val rawId = (obj["id"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
                ?.trim()
                .orEmpty()
            val id = rawId.ifEmpty { "c${index + 1}-import" }
            if (!idPattern.matches(id)) {
                return CollectionDecodeResult(error = "合集 id 不合法：$id")
            }
            if (!ids.add(id)) {
                return CollectionDecodeResult(error = "合集 id 重复：$id")
            }
            val appsEl = obj["apps"] as? JsonArray
                ?: return CollectionDecodeResult(error = "合集「$name」缺少 apps 数组")
            if (appsEl.size > MAX_APPS_PER_COLLECTION) {
                return CollectionDecodeResult(error = "合集「$name」里的仓库超过上限（最多 $MAX_APPS_PER_COLLECTION 个）")
            }
            val apps = ArrayList<String>()
            val seen = HashSet<String>()
            for (appEl in appsEl) {
                val primitive = appEl as? JsonPrimitive
                if (primitive == null || !primitive.isString) {
                    return CollectionDecodeResult(error = "合集「$name」里的仓库只能是字符串")
                }
                val text = primitive.content.trim()
                if (text.isEmpty()) continue
                val repo = parseRepo(text)
                    ?: return CollectionDecodeResult(error = "合集「$name」里有无法识别的仓库：$text")
                if (seen.add(repo.lowercase())) apps.add(repo)
            }
            out.add(LocalCollection(id = id, name = name, apps = apps))
        }
        return CollectionDecodeResult(collections = out)
    }

    /** 把 owner/repo 或 GitHub 仓库链接归一成 owner/repo；拒绝作者页、其他平台和非法字符。 */
    fun parseRepo(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.length > 200) return null
        val noScheme = trimmed
            .substringBefore('#')
            .substringBefore('?')
            .removePrefix("https://")
            .removePrefix("http://")
        val segments = noScheme.split('/').filter { it.isNotEmpty() }
        val isGitHubUrl = segments.firstOrNull()?.lowercase() in
            setOf("github.com", "raw.githubusercontent.com", "api.github.com")
        // 裸 owner/repo 只能是两段；GitHub 链接允许带 tree/releases 等后续路径
        if (!isGitHubUrl && segments.size != 2) return null
        val (type, name) = FavoriteTarget.parse(trimmed) ?: return null
        if (type != "repo") return null
        val parts = name.split('/')
        if (parts.size != 2) return null
        val owner = parts[0]
        val repo = parts[1].removeSuffix(".git")
        if (!ownerPattern.matches(owner) || owner.startsWith("-") || owner.endsWith("-")) return null
        if (repo.isEmpty() || repo == "." || repo == ".." || !repoPattern.matches(repo)) return null
        return "$owner/$repo"
    }

    fun validId(id: String): Boolean = idPattern.matches(id)
}
package io.github.mihsian77.mirrorhub

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

/** 仓库根目录 feedback.json 的远端配置；发版后部署中继只需改这个文件。 */
@Serializable
data class FeedbackConfig(
    @SerialName("relay_urls") val relayUrls: List<String> = emptyList(),
)

@Serializable
data class FeedbackPayload(
    val kind: String,
    val title: String,
    val body: String,
    @SerialName("node_url") val nodeUrl: String = "",
    val contact: String = "",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("app_version_code") val appVersionCode: Long = 0L,
    @SerialName("android_api") val androidApi: Int = 0,
    val abis: String = "",
    /** 蜜罐字段，正常客户端始终为空；Worker 收到非空值直接丢弃。 */
    val website: String = "",
)

data class FeedbackDraft(
    val kind: String,
    val title: String,
    val content: String,
    val nodeUrl: String = "",
    val contact: String = "",
    val appVersion: String = "",
    val appVersionCode: Long = 0L,
    val androidApi: Int = 0,
    val abis: String = "",
)

object Feedback {
    const val KIND_BUG = "bug"
    const val KIND_NODE = "node"
    const val REPO = "mihsian77/MirrorHub"
    const val MAX_TITLE = 120
    const val MAX_CONTENT = 4000
    const val MAX_NODE_URL = 300
    const val MAX_CONTACT = 120

    fun normalizeVersionTag(version: String): String = version.trim().removePrefix("v").removePrefix("V")

    /** 接受 example.com 或 https://example.com；只允许 https，且不能带账号密码、查询串或锚点。 */
    fun normalizeNodeUrl(input: String): String? {
        var s = input.trim()
        if (s.isEmpty()) return null
        if (!s.startsWith("https://", ignoreCase = true)) {
            if (s.contains("://")) return null
            s = "https://$s"
        }
        if (s.length > MAX_NODE_URL) return null
        val uri = runCatching { URI(s) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.userInfo != null) return null
        if (uri.rawQuery != null || uri.rawFragment != null) return null
        val host = uri.host?.trim().orEmpty()
        if (host.isEmpty() || host.startsWith(".") || host.endsWith(".") || host.contains(" ")) return null
        return s.trimEnd('/')
    }

    fun effectiveTitle(draft: FeedbackDraft): String {
        val t = draft.title.trim()
        if (draft.kind == KIND_NODE) {
            val url = normalizeNodeUrl(draft.nodeUrl).orEmpty()
            return if (t.isEmpty()) "[新节点] ${url.ifEmpty { "节点地址待补充" }}" else t
        }
        return if (t.isEmpty()) "" else "[反馈] $t"
    }

    /** 返回 null 表示通过，否则返回给用户看的中文原因。 */
    fun validate(draft: FeedbackDraft): String? {
        if (draft.kind != KIND_BUG && draft.kind != KIND_NODE) return "请选择反馈类型"
        val title = draft.title.trim()
        if (title.length > MAX_TITLE) return "标题不能超过 $MAX_TITLE 个字"
        val content = draft.content.trim()
        if (content.length < 5) return "正文至少写 5 个字，方便定位问题"
        if (content.length > MAX_CONTENT) return "正文不能超过 $MAX_CONTENT 个字"
        if (draft.contact.trim().length > MAX_CONTACT) return "联系方式不能超过 $MAX_CONTACT 个字"
        if (draft.kind == KIND_NODE) {
            if (normalizeNodeUrl(draft.nodeUrl) == null) return "请填写有效的 https 节点地址，例如 https://example.com"
            if (title.isEmpty() && draft.nodeUrl.trim().length > MAX_TITLE - 6) return "节点地址过长，请缩短或填写标题"
        } else if (title.isEmpty()) {
            return "请填写标题"
        }
        return null
    }

    fun buildBody(draft: FeedbackDraft): String {
        val normalizedUrl = if (draft.kind == KIND_NODE) normalizeNodeUrl(draft.nodeUrl).orEmpty() else ""
        val kind = if (draft.kind == KIND_NODE) "新节点" else "问题反馈"
        return buildString {
            appendLine("### 类型")
            appendLine(kind)
            appendLine()
            appendLine("### 描述")
            appendLine(draft.content.trim())
            if (normalizedUrl.isNotEmpty()) {
                appendLine()
                appendLine("### 节点地址")
                appendLine(normalizedUrl)
            }
            val contact = draft.contact.trim()
            if (contact.isNotEmpty()) {
                appendLine()
                appendLine("### 联系方式（可选）")
                appendLine(contact)
            }
            appendLine()
            appendLine("### 客户端信息")
            appendLine("- MirrorHub v${draft.appVersion.ifBlank { "未知" }} (build ${draft.appVersionCode})")
            appendLine("- Android API ${draft.androidApi}")
            appendLine("- ABI ${draft.abis.ifBlank { "未知" }}")
            append("- 来自应用内反馈入口，未附带账号、设备标识或日志")
        }
    }

    fun toPayload(draft: FeedbackDraft): FeedbackPayload {
        val normalizedUrl = if (draft.kind == KIND_NODE) normalizeNodeUrl(draft.nodeUrl).orEmpty() else ""
        return FeedbackPayload(
            kind = draft.kind,
            title = effectiveTitle(draft),
            body = buildBody(draft),
            nodeUrl = normalizedUrl,
            contact = draft.contact.trim(),
            appVersion = draft.appVersion.trim(),
            appVersionCode = draft.appVersionCode,
            androidApi = draft.androidApi,
            abis = draft.abis.trim(),
        )
    }

    fun githubIssueUrl(draft: FeedbackDraft): String {
        val base = "https://github.com/$REPO/issues/new"
        val title = URLEncoder.encode(effectiveTitle(draft), "UTF-8").replace("+", "%20")
        val body = URLEncoder.encode(buildBody(draft), "UTF-8").replace("+", "%20")
        return "$base?title=$title&body=$body"
    }

    fun parseConfig(text: String?): FeedbackConfig? {
        if (text.isNullOrBlank()) return null
        val o = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        // 必须至少有 relay_urls 字段，避免把任意 JSON（例如错误响应）当成空配置
        if (!o.containsKey("relay_urls")) return null
        val arr = runCatching { o["relay_urls"]?.jsonArray }.getOrNull().orEmpty()
        val urls = arr.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            .mapNotNull { endpointFor(it) }
            .distinct()
            .take(5)
        return FeedbackConfig(urls)
    }

    /** relay_urls 里填 Worker 根地址，也兼容直接填完整 /v1/feedback 地址。 */
    fun endpointFor(base: String): String? {
        val s = base.trim().trimEnd('/')
        if (s.length > 300) return null
        val uri = runCatching { URI(s) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) return null
        if (uri.userInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        return if (s.endsWith("/v1/feedback")) s else "$s/v1/feedback"
    }

    data class SubmitResult(val ok: Boolean, val issueUrl: String? = null, val error: String? = null)

    /**
     * 向中继提交一条反馈。只用 HTTPS，响应体最多读 64 KB，不跟随重定向（避免 POST 被带到未知地址）。
     */
    fun submit(
        relayBase: String,
        draft: FeedbackDraft,
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 12_000,
    ): SubmitResult {
        val endpoint = endpointFor(relayBase) ?: return SubmitResult(false, error = "中继地址不是有效的 https 地址")
        val invalid = validate(draft)
        if (invalid != null) return SubmitResult(false, error = invalid)
        val payload = toPayload(draft)
        val bodyBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        if (bodyBytes.size > 64 * 1024) return SubmitResult(false, error = "内容太长，请缩短后再提交")
        val conn = runCatching { URL(endpoint).openConnection() as HttpURLConnection }.getOrNull()
            ?: return SubmitResult(false, error = "匿名提交通道地址无效")
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = false
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "MirrorHub-Client/${draft.appVersion.ifBlank { "0" }}")
            conn.setFixedLengthStreamingMode(bodyBytes.size)
            conn.outputStream.use { it.write(bodyBytes) }
            val code = conn.responseCode
            val text = runCatching {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                stream?.use { HttpLimits.readText(it, 64 * 1024) } ?: ""
            }.getOrDefault("")
            val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            val ok = obj?.get("ok")?.jsonPrimitive?.booleanOrNull == true
            if (code in 200..299 && ok) {
                val issueUrl = obj?.get("issue_url")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("https://") }
                SubmitResult(true, issueUrl = issueUrl)
            } else {
                val serverError = obj?.get("error")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val message = when {
                    code == 429 -> "提交过于频繁，请稍后再试"
                    code == 400 && serverError.isNotEmpty() && serverError.length <= 80 -> serverError
                    code == 400 -> "提交内容未通过校验"
                    code == 503 -> "匿名提交通道暂时不可用，请稍后再试"
                    else -> "匿名提交失败（HTTP $code）"
                }
                SubmitResult(false, error = message)
            }
        } catch (e: Exception) {
            SubmitResult(false, error = "连不上匿名提交通道，可复制内容或改用系统分享")
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
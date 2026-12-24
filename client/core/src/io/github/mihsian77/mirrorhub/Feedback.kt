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
import java.util.UUID

/** 仓库根目录 feedback.json 的远端配置；发版后部署中继只需改这个文件。 */
@Serializable
data class FeedbackConfig(
    @SerialName("relay_urls") val relayUrls: List<String> = emptyList(),
)

/** 同一来源的反馈配置与其 Ed25519 分离签名地址，必须成对拉取和校验。 */
data class FeedbackConfigSource(val configUrl: String, val sigUrl: String)

@Serializable
data class FeedbackPayload(
    val kind: String,
    val title: String,
    /** 用户填写的问题描述原文；Issue 的 Markdown 结构由中继统一组装。 */
    val body: String,
    @SerialName("node_url") val nodeUrl: String = "",
    val contact: String = "",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("app_version_code") val appVersionCode: Long = 0L,
    @SerialName("android_api") val androidApi: Int = 0,
    val abis: String = "",
    /** 一次提交的重试共用同一个请求号，中继配置 KV 时可按它去重。 */
    @SerialName("request_id") val requestId: String = "",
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
    const val MAX_GITHUB_ISSUE_URL = 7000
    const val CONFIG_URL = "https://raw.githubusercontent.com/mihsian77/MirrorHub/main/feedback.json"
    const val CONFIG_SIG_URL = "https://raw.githubusercontent.com/mihsian77/MirrorHub/main/feedback.sig"
    private const val URL_TRUNCATED_SUFFIX = "\n\n…（内容较长，链接已截断；完整内容请用复制内容或系统分享）"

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
            body = draft.content.trim(),
            nodeUrl = normalizedUrl,
            contact = draft.contact.trim(),
            appVersion = draft.appVersion.trim(),
            appVersionCode = draft.appVersionCode,
            androidApi = draft.androidApi,
            abis = draft.abis.trim(),
        )
    }

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun issueUrl(base: String, encodedTitle: String, body: String): String =
        "$base?title=$encodedTitle&body=${encodeQuery(body)}"

    /**
     * GitHub 预填 Issue 链接放在 URL 查询串里，中文编码后会膨胀到 9 倍。
     * 超长时只截断正文并附提示，避免生成几十 KB 的链接被浏览器或系统截掉。
     */
    fun githubIssueUrl(draft: FeedbackDraft, maxLength: Int = MAX_GITHUB_ISSUE_URL): String {
        val base = "https://github.com/$REPO/issues/new"
        val title = encodeQuery(effectiveTitle(draft))
        val body = buildBody(draft)
        val full = issueUrl(base, title, body)
        if (full.length <= maxLength) return full
        var low = 0
        var high = body.length
        while (low < high) {
            val mid = (low + high + 1) / 2
            val candidate = issueUrl(base, title, body.take(mid) + URL_TRUNCATED_SUFFIX)
            if (candidate.length <= maxLength) low = mid else high = mid - 1
        }
        return issueUrl(base, title, body.take(low) + URL_TRUNCATED_SUFFIX)
    }

    /** 远端 feedback.json 必须通过内置数据公钥验签；缺签名、非法 Base64 或内容被改都拒绝。 */
    fun verifyConfigSignature(text: String?, signatureBase64: String?): Boolean {
        if (text.isNullOrBlank() || signatureBase64.isNullOrBlank()) return false
        return NodeSignature.verify(text, signatureBase64)
    }

    /** 从远端 feedback.json 与其签名地址里挑出支持 raw 的镜像，直连地址始终排第一且成对返回。 */
    fun configSources(candidates: List<Candidate>, stamp: Long, limit: Int = 10): List<FeedbackConfigSource> {
        val configTarget = GitHubUrl.parse(CONFIG_URL)
        val sigTarget = GitHubUrl.parse(CONFIG_SIG_URL)
        fun stamped(url: String): String = "$url${if ('?' in url) '&' else '?'}x=$stamp"
        return buildList {
            add(FeedbackConfigSource(stamped(CONFIG_URL), stamped(CONFIG_SIG_URL)))
            candidates.asSequence()
                .filter { it.capabilities.contains("raw") }
                .sortedBy { it.latencyMs ?: Int.MAX_VALUE }
                .take(limit)
                .forEach { c ->
                    val config = runCatching { LinkBuilder.build(c.url, c.urlTemplate, configTarget) }.getOrNull()
                    val sig = runCatching { LinkBuilder.build(c.url, c.urlTemplate, sigTarget) }.getOrNull()
                    if (!config.isNullOrBlank() && !sig.isNullOrBlank()) {
                        add(FeedbackConfigSource(stamped(config), stamped(sig)))
                    }
                }
        }.distinct()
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

    fun failureMessage(code: Int, serverError: String?): String {
        val error = serverError?.trim().orEmpty()
        val mapped = when (error) {
            "invalid_kind" -> "请选择反馈类型"
            "title_required" -> "请填写标题"
            "body_too_short" -> "正文至少写 5 个字，方便定位问题"
            "body_too_long", "payload_too_large" -> "内容太长，请缩短后再提交"
            "invalid_node_url" -> "请填写有效的 https 节点地址"
            "rejected", "invalid_json", "invalid_payload" -> "提交内容未通过校验"
            "json_required" -> "提交内容格式有误，请重试"
            "relay_not_configured" -> "匿名提交通道尚未配置，可复制内容或改用系统分享"
            "upstream_unreachable", "upstream_error" -> "匿名提交通道暂时不可用，请稍后再试"
            "upstream_rate_limited", "rate_limited" -> "提交过于频繁，请稍后再试"
            else -> null
        }
        if (mapped != null) return mapped
        val hasChinese = error.any { it in '\u4e00'..'\u9fff' }
        return when {
            code == 429 -> "提交过于频繁，请稍后再试"
            code == 413 -> "内容太长，请缩短后再提交"
            code == 400 && error.isNotEmpty() && error.length <= 80 && hasChinese -> error
            code == 400 -> "提交内容未通过校验"
            code == 503 -> "匿名提交通道暂时不可用，请稍后再试"
            else -> "匿名提交失败（HTTP $code）"
        }
    }

    /**
     * 向中继提交一条反馈。只用 HTTPS，响应体最多读 64 KB，不跟随重定向（避免 POST 被带到未知地址）。
     * 同一次提交依次尝试多个中继时复用 requestId，配置了去重存储的中继可避免超时重试重复建 Issue。
     */
    fun submit(
        relayBase: String,
        draft: FeedbackDraft,
        requestId: String = UUID.randomUUID().toString(),
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 12_000,
    ): SubmitResult {
        val endpoint = endpointFor(relayBase) ?: return SubmitResult(false, error = "中继地址不是有效的 https 地址")
        val invalid = validate(draft)
        if (invalid != null) return SubmitResult(false, error = invalid)
        val payload = payloadFor(draft, requestId)
        return postFeedback(endpoint, payload, connectTimeoutMs, readTimeoutMs)
    }

    /** 组装匿名提交请求体；同一次提交尝试多个中继时传入同一个 requestId。 */
    internal fun payloadFor(draft: FeedbackDraft, requestId: String): FeedbackPayload =
        toPayload(draft).copy(requestId = requestId)

    /** 实际 POST 实现；单独拆出来让单测能对本地 HTTP 服务验证响应码、重定向和错误映射。 */
    internal fun postFeedback(
        endpoint: String,
        payload: FeedbackPayload,
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 12_000,
    ): SubmitResult {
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
            conn.setRequestProperty("User-Agent", "MirrorHub-Client/${payload.appVersion.ifBlank { "0" }}")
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
                val serverError = obj?.get("error")?.jsonPrimitive?.contentOrNull
                SubmitResult(false, error = failureMessage(code, serverError))
            }
        } catch (e: Exception) {
            SubmitResult(false, error = "连不上匿名提交通道，可复制内容或改用系统分享")
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
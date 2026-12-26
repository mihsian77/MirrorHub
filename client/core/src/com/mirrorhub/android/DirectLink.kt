package com.mirrorhub.android

import java.io.IOException
import java.net.IDN
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** 直链下载的探测结果；host/fileName 用于界面和凭证，不带 query。 */
data class DirectProbe(
    /** 用户粘贴的原始直链（可能带签名 query），只用于请求与本地续传绑定 */
    val url: String = "",
    /** 跟随重定向后的最终地址，同样只用于请求 */
    val finalUrl: String = "",
    val host: String = "",
    val fileName: String = "",
    val size: Long? = null,
    val acceptRanges: Boolean = false,
    val etag: String? = null,
    val lastModified: String? = null,
    val contentType: String? = null,
)

/** 直链失败的固定错误码与中文说明；不把带 query 的 URL 拼进错误文本。 */
object DirectFailure {
    const val CANCELLED = "cancelled"
    const val INVALID_URL = "invalid_url"
    const val UNSUPPORTED_SCHEME = "unsupported_scheme"
    const val HTML_PAGE = "html_page"
    const val BLOCKED_HOST = "blocked_host"
    const val BAD_REDIRECT = "bad_redirect"
    const val TOO_MANY_REDIRECTS = "too_many_redirects"
    const val DNS_FAILED = "dns_failed"
    const val TIMEOUT = "timeout"
    const val TLS_FAILED = "tls_failed"
    const val CONNECT_FAILED = "connect_failed"
    const val RANGE_MISMATCH = "range_mismatch"
    const val SIZE_MISMATCH = "size_mismatch"
    const val SHA256_MISMATCH = "sha256_mismatch"
    const val WRITE_FAILED = "write_failed"

    private val KNOWN = setOf(
        CANCELLED, INVALID_URL, UNSUPPORTED_SCHEME, HTML_PAGE, BLOCKED_HOST, BAD_REDIRECT,
        TOO_MANY_REDIRECTS, DNS_FAILED, TIMEOUT, TLS_FAILED, CONNECT_FAILED,
        RANGE_MISMATCH, SIZE_MISMATCH, SHA256_MISMATCH, WRITE_FAILED,
    )

    fun isCode(raw: String?): Boolean {
        val code = raw.orEmpty().trim()
        if (code in KNOWN) return true
        return code.startsWith("http_") && code.removePrefix("http_").toIntOrNull() != null
    }

    fun message(code: String?): String {
        val c = code.orEmpty().trim()
        return when {
            c == HTML_PAGE -> "这是网页不是直链，请粘贴文件下载地址"
            c == BLOCKED_HOST -> "目标地址指向本机或局域网，已拒绝"
            c == BAD_REDIRECT -> "源站重定向到了不支持的地址"
            c == TOO_MANY_REDIRECTS -> "源站重定向次数过多"
            c == DNS_FAILED -> "域名解析失败，检查网络"
            c == TIMEOUT -> "源站响应超时"
            c == TLS_FAILED -> "TLS 握手失败"
            c == CONNECT_FAILED -> "连接源站失败，检查网络或链接是否有效"
            c == INVALID_URL -> "链接格式不对"
            c == UNSUPPORTED_SCHEME -> "暂只支持 HTTP(S) 直链"
            c == RANGE_MISMATCH -> "源站返回的分段范围或文件大小变了，请重试"
            c == SIZE_MISMATCH -> "传输长度不完整，重试可续传"
            c == SHA256_MISMATCH -> "文件校验没过（SHA-256 不一致）"
            c == WRITE_FAILED -> "写入本地文件失败，检查存储空间"
            c == CANCELLED -> "已取消"
            c.startsWith("http_") -> {
                val status = c.removePrefix("http_").toIntOrNull()
                when (status) {
                    401, 403 -> "返回 $status（源站拒绝访问）"
                    404, 410 -> "返回 $status（文件不存在或已失效）"
                    429 -> "返回 429（请求过多，稍后再试）"
                    in 500..599 -> "返回 $status（源站出错）"
                    null -> "源站出错"
                    else -> "返回 $status"
                }
            }
            else -> "连接失败，请检查网络或链接是否有效"
        }
    }
}

/** 非 GitHub HTTP(S) 直链的解析、文件名清洗与地址安全判断。 */
object DirectLink {

    const val FALLBACK_NAME = "download.bin"
    const val BINDING_PREFIX = "source_direct"

    val GITHUB_HOSTS = setOf("github.com", "raw.githubusercontent.com", "codeload.github.com")

    private val UNSUPPORTED_SCHEMES = setOf(
        "magnet", "ed2k", "thunder", "ftp", "ftps", "sftp", "smb", "file", "data", "javascript",
    )

    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*):")

    data class HttpUrl(
        val url: String,
        val host: String,
        val displayHost: String,
        val fileName: String?,
    )

    /** 识别已知但不是 HTTP(S) 直链的协议，用于粘贴后直接给出明确提示。 */
    fun unsupportedScheme(input: String): String? {
        val scheme = SCHEME.find(input.trim())?.groupValues?.get(1)?.lowercase() ?: return null
        return scheme.takeIf { it in UNSUPPORTED_SCHEMES }
    }

    fun hasHttpScheme(input: String): Boolean {
        val scheme = SCHEME.find(input.trim())?.groupValues?.get(1)?.lowercase() ?: return false
        return scheme == "http" || scheme == "https"
    }

    /** 只接受 http/https、主机非空、没有 userinfo 的 URL；去掉 fragment，保留 query 供请求。 */
    fun parseHttp(input: String): HttpUrl? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val noFragment = trimmed.substringBefore('#').trim()
        val uri = runCatching { URI(noFragment) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val rawAuthority = uri.rawAuthority.orEmpty()
        if (rawAuthority.contains('@')) return null
        val rawHost = uri.host?.trim()?.trim('[', ']')?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
        val host = runCatching { IDN.toASCII(rawHost).lowercase() }.getOrDefault(rawHost)
        if (host.isBlank()) return null
        if (uri.isOpaque) return null
        val port = uri.port
        val displayHost = when {
            port > 0 && !((scheme == "http" && port == 80) || (scheme == "https" && port == 443)) -> "$host:$port"
            else -> host
        }
        val normalized = uri.toASCIIString()
        val pathName = uri.path.orEmpty().substringAfterLast('/').takeIf { it.isNotBlank() }
        return HttpUrl(
            url = normalized,
            host = host,
            displayHost = displayHost,
            fileName = pathName?.let { sanitizeName(it) }?.takeIf { it != FALLBACK_NAME },
        )
    }

    /** 路径最后一段 → 兜底 download.bin；文件名取不到时返回 null。 */
    fun fileNameFromUrl(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val raw = uri.path.orEmpty().substringAfterLast('/').takeIf { it.isBlank().not() } ?: return null
        val decoded = runCatching { URLDecoder.decode(raw.replace("+", "%2B"), StandardCharsets.UTF_8.name()) }
            .getOrNull() ?: raw
        val cleaned = sanitizeName(decoded)
        return cleaned.takeIf { it.isNotBlank() && it != "download" }
    }

    /**
     * Content-Disposition 文件名：优先 RFC 5987 的 filename*，再 filename。
     * 不合法或为空返回 null，让调用方继续走 URL path。
     */
    fun fileNameFromDisposition(header: String?): String? {
        val raw = header?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val star = Regex("(?i)(?:^|;)\\s*filename\\*\\s*=\\s*([^;]+)").find(raw)?.groupValues?.get(1)?.trim()
        if (!star.isNullOrBlank()) {
            val value = star.trim('"')
            val decoded = if (value.contains("''")) {
                val encoded = value.substringAfter("''")
                runCatching { URLDecoder.decode(encoded.replace("+", "%2B"), StandardCharsets.UTF_8.name()) }
                    .getOrNull() ?: encoded
            } else {
                runCatching { URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name()) }
                    .getOrNull() ?: value
            }
            val name = sanitizeName(decoded)
            if (name.isNotBlank()) return name
        }
        val plain = Regex("(?i)(?:^|;)\\s*filename\\s*=\\s*(?:\"((?:\\\\.|[^\"])*)\"|([^;]+))").find(raw)
        val g1 = plain?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() }
        val g2 = plain?.groupValues?.getOrNull(2)?.takeIf { it.isNotEmpty() }
        val value = (g1 ?: g2)?.trim()?.replace("\\\"", "\"")?.trim('"') ?: return null
        val name = sanitizeName(value)
        return name.takeIf { it.isNotBlank() && it != "download" }
    }

    /** 清洗文件名：去路径分隔符、控制字符、尾部点和空格；超长时保留扩展名。 */
    fun sanitizeName(raw: String): String {
        val trimmed = raw.trim().trimEnd('.', ' ')
        if (trimmed.isBlank()) return FALLBACK_NAME
        val cleaned = DownloadFiles.sanitize(trimmed).trimEnd('.', ' ')
        val name = cleaned.ifBlank { FALLBACK_NAME }
        return if (name == "download") FALLBACK_NAME else name
    }

    /** 网页响应：text/html 且没有 attachment 文件名，不落盘成 .html 伪装下载成功。 */
    fun isHtmlResponse(contentType: String?, contentDisposition: String?): Boolean {
        val type = contentType.orEmpty().lowercase()
        val html = type.startsWith("text/html") || type.startsWith("application/xhtml")
        if (!html) return false
        val disp = contentDisposition.orEmpty().lowercase()
        return !disp.contains("attachment")
    }

    fun isBlockedHostName(host: String): Boolean {
        val h = host.trim().trim('[', ']').trimEnd('.').lowercase()
        return h == "localhost" || h.endsWith(".localhost") || h == "0.0.0.0"
    }

    /** 本机、局域网、链路本地、CGNAT、IPv6 ULA/link-local 等一律拒绝。 */
    fun isBlockedAddress(address: InetAddress): Boolean {
        if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress ||
            address.isAnyLocalAddress || address.isMulticastAddress
        ) return true
        val bytes = address.address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xff
            val b1 = bytes[1].toInt() and 0xff
            if (b0 == 0 || b0 == 10 || b0 == 127) return true
            if (b0 == 172 && b1 in 16..31) return true
            if (b0 == 192 && b1 == 168) return true
            if (b0 == 169 && b1 == 254) return true
            if (b0 == 100 && b1 in 64..127) return true
        } else if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xff
            val b1 = bytes[1].toInt() and 0xff
            if ((b0 and 0xfe) == 0xfc) return true
            if (b0 == 0xfe && (b1 and 0xc0) == 0x80) return true
            val mapped = (0..9).all { bytes[it].toInt() == 0 } && bytes[10].toInt() == 0xff && bytes[11].toInt() == 0xff
            if (mapped) {
                val v4 = bytes.copyOfRange(12, 16)
                return isBlockedAddress(InetAddress.getByAddress(v4))
            }
        }
        return false
    }

    /** 展示用来源：host + 文件名，不带 query 与路径参数。 */
    fun displaySource(url: String): String {
        val parsed = parseHttp(url) ?: return "源站直链"
        val name = fileNameFromUrl(url) ?: FALLBACK_NAME
        return "${parsed.displayHost}/$name"
    }

    /** 下载凭证里的来源地址：host + 文件名，不含 query。 */
    fun receiptUrl(url: String): String {
        val parsed = parseHttp(url) ?: return "源站直链"
        val name = fileNameFromUrl(url) ?: FALLBACK_NAME
        return "https://${parsed.displayHost}/$name"
    }

    /** .meta 里不落明文 query：直链绑定用整条 URL 的 SHA-256，GitHub 地址保持原样。 */
    fun bindingKey(url: String): String {
        val kind = runCatching { GitHubUrl.parse(url).kind }.getOrNull()
        return if (kind == GitHubUrl.Kind.DIRECT) {
            "$BINDING_PREFIX:" + FileHash.sha256(url.toByteArray(StandardCharsets.UTF_8))
        } else url
    }
}
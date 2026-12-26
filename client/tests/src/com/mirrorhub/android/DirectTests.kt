package com.mirrorhub.android

import java.io.Closeable
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private data class TestRequest(val method: String, val target: String, val headers: Map<String, String>)

private class TestServer(private val handler: (TestRequest, OutputStream) -> Unit) : Closeable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "direct-test-http").apply { isDaemon = true }
    }
    @Volatile
    private var closed = false
    val port: Int get() = socket.localPort
    val records = Collections.synchronizedList(mutableListOf<String>())

    init {
        Thread({
            while (!closed) {
                val client = try {
                    socket.accept()
                } catch (e: Exception) {
                    if (closed) null else continue
                }
                if (client == null) continue
                pool.submit {
                    client.use { s ->
                        try {
                            val reader = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                            val requestLine = reader.readLine() ?: return@use
                            val headers = LinkedHashMap<String, String>()
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                val idx = line.indexOf(':')
                                if (idx > 0) {
                                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                                }
                            }
                            val parts = requestLine.split(" ")
                            val req = TestRequest(
                                method = parts.getOrElse(0) { "" },
                                target = parts.getOrElse(1) { "" },
                                headers = headers,
                            )
                            records.add("${req.method} ${req.target} range=${headers["range"].orEmpty()}")
                            handler(req, s.getOutputStream())
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }, "direct-test-accept").apply { isDaemon = true }.start()
    }

    fun url(path: String): String = "http://127.0.0.1:$port$path"

    override fun close() {
        closed = true
        runCatching { socket.close() }
        pool.shutdownNow()
    }
}

private fun reasonOf(code: Int): String = when (code) {
    200 -> "OK"
    206 -> "Partial Content"
    301 -> "Moved Permanently"
    302 -> "Found"
    405 -> "Method Not Allowed"
    416 -> "Range Not Satisfiable"
    else -> "Status"
}

private fun respond(
    req: TestRequest,
    out: OutputStream,
    code: Int,
    headers: Map<String, String>,
    body: ByteArray = ByteArray(0),
) {
    val sb = StringBuilder("HTTP/1.1 $code ${reasonOf(code)}\r\n")
    headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
    if (!headers.keys.any { it.equals("Connection", true) }) sb.append("Connection: close\r\n")
    sb.append("\r\n")
    out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    if (req.method != "HEAD" && body.isNotEmpty()) out.write(body)
    out.flush()
}

private fun parseRange(req: TestRequest, total: Long): LongArray? {
    val raw = req.headers["range"] ?: return null
    val m = Regex("bytes=(\\d+)-(\\d*)").find(raw.trim()) ?: return null
    val start = m.groupValues[1].toLongOrNull() ?: return null
    val endText = m.groupValues[2]
    val end = if (endText.isEmpty()) total - 1 else minOf(endText.toLongOrNull() ?: return null, total - 1)
    return longArrayOf(start, end)
}

private fun serveFile(
    req: TestRequest,
    out: OutputStream,
    body: ByteArray,
    acceptRanges: Boolean = true,
    etag: String = "\"v1\"",
    contentType: String = "application/octet-stream",
    disposition: String? = null,
) {
    val headers = LinkedHashMap<String, String>()
    headers["Content-Type"] = contentType
    headers["ETag"] = etag
    headers["Accept-Ranges"] = if (acceptRanges) "bytes" else "none"
    disposition?.let { headers["Content-Disposition"] = it }
    if (req.method == "HEAD") {
        headers["Content-Length"] = body.size.toString()
        respond(req, out, 200, headers)
        return
    }
    val total = body.size.toLong()
    val range = if (acceptRanges) parseRange(req, total) else null
    if (range != null) {
        val start = range[0]
        val end = range[1]
        if (start >= total || start < 0 || end < start) {
            respond(req, out, 416, mapOf("Content-Range" to "bytes */$total", "Content-Length" to "0"))
            return
        }
        val slice = body.copyOfRange(start.toInt(), end.toInt() + 1)
        headers["Content-Length"] = slice.size.toString()
        headers["Content-Range"] = "bytes $start-$end/$total"
        respond(req, out, 206, headers, slice)
        return
    }
    headers["Content-Length"] = body.size.toString()
    respond(req, out, 200, headers, body)
}

private fun serveSlow(req: TestRequest, out: OutputStream, body: ByteArray, acceptRanges: Boolean) {
    val headers = LinkedHashMap<String, String>()
    headers["Content-Type"] = "application/octet-stream"
    headers["ETag"] = "\"v1\""
    headers["Accept-Ranges"] = if (acceptRanges) "bytes" else "none"
    if (req.method == "HEAD") {
        headers["Content-Length"] = body.size.toString()
        respond(req, out, 200, headers)
        return
    }
    val total = body.size.toLong()
    val range = if (acceptRanges) parseRange(req, total) else null
    val start = range?.get(0) ?: 0L
    val end = range?.get(1) ?: (total - 1)
    val slice = body.copyOfRange(start.toInt(), end.toInt() + 1)
    headers["Content-Length"] = slice.size.toString()
    if (range != null) headers["Content-Range"] = "bytes $start-$end/$total"
    val sb = StringBuilder("HTTP/1.1 ${if (range != null) 206 else 200} ${reasonOf(if (range != null) 206 else 200)}\r\n")
    headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
    sb.append("Connection: close\r\n\r\n")
    out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    val first = minOf(slice.size, 64 * 1024)
    out.write(slice, 0, first)
    out.flush()
    if (slice.size > first) {
        try {
            Thread.sleep(1500)
            out.write(slice, first, slice.size - first)
            out.flush()
        } catch (_: Exception) {
        }
    }
}

private val PUBLIC_TEST_ADDRESS = InetAddress.getByName("93.184.216.34")

private fun allowLocalTestServer() {
    DirectDownloader.testAddressResolver = { arrayOf(PUBLIC_TEST_ADDRESS) }
}

private fun clearLocalTestResolver() {
    DirectDownloader.testAddressResolver = null
}

private fun withDir(block: (File) -> Unit) {
    val dir = File.createTempFile("mh-direct-", "")
    dir.delete()
    dir.mkdirs()
    try {
        block(dir)
    } finally {
        dir.deleteRecursively()
    }
}

private fun patternBytes(size: Int): ByteArray =
    ByteArray(size) { i -> ((i * 31 + i / 7) and 0xff).toByte() }

private fun requestLines(records: List<String>, prefix: String): List<String> =
    records.filter { it.startsWith(prefix) }

private fun errorCodeOf(block: () -> Unit): String? =
    (runCatching(block).exceptionOrNull() as? DirectException)?.code

internal fun runDirectTests() {
    // ---------- DirectLink 解析、展示与绑定 ----------
    val direct = GitHubUrl.parse("https://cdn.example.com/files/app.apk?token=secret&x=1#frag")
    eq("direct.kind", GitHubUrl.Kind.DIRECT, direct.kind)
    eq("direct.original.query", "https://cdn.example.com/files/app.apk?token=secret&x=1", direct.original)
    eq("direct.host", "cdn.example.com", direct.host)
    eq("direct.file", "app.apk", direct.fileName)
    eq("direct.http.kind", GitHubUrl.Kind.DIRECT, GitHubUrl.parse("http://example.com/a.bin").kind)
    eq("direct.disp", "cdn.example.com/app.apk", DirectLink.displaySource(direct.original))
    check("direct.disp.noquery", !DirectLink.displaySource(direct.original).contains("secret"))
    eq("direct.receipt", "https://cdn.example.com/app.apk", DirectLink.receiptUrl(direct.original))
    check("direct.receipt.noquery", !DirectLink.receiptUrl(direct.original).contains("secret"))
    eq("direct.receipt.port", "https://cdn.example.com:8443/app.apk", DirectLink.receiptUrl("https://cdn.example.com:8443/app.apk?token=1"))
    eq("direct.receipt.bad", "源站直链", DirectLink.receiptUrl("not a url?token=secret"))
    eq("direct.disp.nofile", "cdn.example.com/download.bin", DirectLink.displaySource("https://cdn.example.com/"))
    eq("direct.port", "example.com:8080", GitHubUrl.parse("https://example.com:8080/a?x=1").host)
    eq("direct.port.default", "example.com", GitHubUrl.parse("https://example.com:443/a").host)
    eq("direct.binding.prefix", true, DirectLink.bindingKey(direct.original).startsWith("source_direct:"))
    check("direct.binding.noquery", !DirectLink.bindingKey(direct.original).contains("secret"))
    eq("direct.binding.stable", DirectLink.bindingKey(direct.original), DirectLink.bindingKey("https://cdn.example.com/files/app.apk?token=secret&x=1"))
    check("direct.binding.query", DirectLink.bindingKey(direct.original) != DirectLink.bindingKey("https://cdn.example.com/files/app.apk?token=other"))
    eq("direct.binding.github", "https://raw.githubusercontent.com/a/b/main/c", DirectLink.bindingKey("https://raw.githubusercontent.com/a/b/main/c"))

    eq("direct.github.raw", GitHubUrl.Kind.RAW, GitHubUrl.parse("https://raw.githubusercontent.com/a/b/main/c").kind)
    eq("direct.github.release", GitHubUrl.Kind.RELEASE, GitHubUrl.parse("https://github.com/a/b/releases/download/v1/x.apk").kind)
    eq("direct.github.codeload", GitHubUrl.Kind.ARCHIVE, GitHubUrl.parse("https://codeload.github.com/a/b/zip/refs/heads/main").kind)

    for (scheme in listOf("magnet", "ed2k", "thunder", "ftp", "ftps", "sftp", "smb", "file", "data", "javascript")) {
        eq("direct.unsupported.$scheme", GitHubUrl.Kind.UNSUPPORTED, GitHubUrl.parse("$scheme://example.com/x").kind)
        eq("direct.unsupported.owner.$scheme", scheme, GitHubUrl.parse("$scheme://example.com/x").owner)
    }
    eq("direct.empty", GitHubUrl.Kind.UNKNOWN, GitHubUrl.parse("   ").kind)
    eq("direct.no.host", GitHubUrl.Kind.UNKNOWN, GitHubUrl.parse("https:///a.bin").kind)
    eq("direct.userinfo", GitHubUrl.Kind.UNKNOWN, GitHubUrl.parse("https://user:pass@example.com/a.bin").kind)
    eq("direct.ftp.message", "暂只支持 HTTP(S) 直链", DirectFailure.message(DirectFailure.UNSUPPORTED_SCHEME))
    eq("direct.html.message", "这是网页不是直链，请粘贴文件下载地址", DirectFailure.message(DirectFailure.HTML_PAGE))
    eq("direct.403.message", "返回 403（源站拒绝访问）", DirectFailure.message("http_403"))
    eq("direct.404.message", "返回 404（文件不存在或已失效）", DirectFailure.message("http_404"))
    eq("direct.429.message", "返回 429（请求过多，稍后再试）", DirectFailure.message("http_429"))
    eq("direct.503.message", "返回 503（源站出错）", DirectFailure.message("http_503"))
    eq("direct.code.http", true, DirectFailure.isCode("http_418"))
    eq("direct.code.bad", false, DirectFailure.isCode("http_x"))
    eq("direct.failure.label", "返回 403（源站拒绝访问）", DownloadFailure.label("source_direct: http_403"))
    eq("direct.failure.route", "直连源站：这是网页不是直链，请粘贴文件下载地址", DownloadFailure.routeLabel("source_direct: html_page"))
    eq("direct.failure.node", "直连源站", DownloadFailure.nodeDisplayName(DownloadFailure.SOURCE_DIRECT_NODE_ID))
    check("direct.failure.isDirect", DownloadFailure.isDirectNode(DownloadFailure.SOURCE_DIRECT_NODE_ID))
    check("direct.failure.isSource", DownloadFailure.isSourceDirect(DownloadFailure.SOURCE_DIRECT_NODE_ID))
    eq("direct.failure.github.label", "文件校验没过（SHA-256 与发布摘要不一致）", DownloadFailure.label("node-x: sha256_mismatch"))
    eq("direct.failure.sha", "文件校验没过（SHA-256 不一致）", DownloadFailure.label("source_direct: sha256_mismatch"))

    // 文件名与清洗
    eq("direct.name.url.space", "a b.bin", DirectLink.fileNameFromUrl("https://example.com/dir/a%20b.bin?x=1"))
    eq("direct.name.url.plus", "a+b.bin", DirectLink.fileNameFromUrl("https://example.com/a+b.bin"))
    eq("direct.name.url.utf8", "测试.zip", DirectLink.fileNameFromUrl("https://example.com/%E6%B5%8B%E8%AF%95.zip"))
    eq("direct.name.disp.plain", "report final.pdf", DirectLink.fileNameFromDisposition("attachment; filename=\"report final.pdf\""))
    eq("direct.name.disp.star", "测试.zip", DirectLink.fileNameFromDisposition("attachment; filename=fallback.zip; filename*=UTF-8''%E6%B5%8B%E8%AF%95.zip"))
    eq("direct.name.disp.traversal", "evil.exe", DirectLink.fileNameFromDisposition("attachment; filename=\"../../evil.exe\""))
    eq("direct.name.disp.empty", null, DirectLink.fileNameFromDisposition("attachment; filename=\"\""))
    eq("direct.name.sanitize.slash", "passwd", DirectLink.sanitizeName("../../etc/passwd"))
    eq("direct.name.sanitize.bslash", "c", DirectLink.sanitizeName("a/b\\c"))
    eq("direct.name.sanitize.trailing", "name", DirectLink.sanitizeName("name...  "))
    eq("direct.name.sanitize.control", "a_b", DirectLink.sanitizeName("a\u0001b"))
    eq("direct.name.sanitize.empty", "download.bin", DirectLink.sanitizeName(" . . "))
    eq("direct.name.sanitize.download", "download.bin", DirectLink.sanitizeName("download"))
    val longName = DirectLink.sanitizeName("a".repeat(200) + ".apk")
    check("direct.name.sanitize.long", longName.length <= 120 && longName.endsWith(".apk"), longName)
    eq("direct.html.plain", true, DirectLink.isHtmlResponse("text/html; charset=utf-8", null))
    eq("direct.html.xhtml", true, DirectLink.isHtmlResponse("application/xhtml+xml", null))
    eq("direct.html.attach", false, DirectLink.isHtmlResponse("text/html", "attachment; filename=\"x.html\""))
    eq("direct.html.octet", false, DirectLink.isHtmlResponse("application/octet-stream", null))

    // 地址安全判断
    check("direct.host.localhost", DirectLink.isBlockedHostName("localhost"))
    check("direct.host.sub", DirectLink.isBlockedHostName("a.localhost"))
    check("direct.host.zero", DirectLink.isBlockedHostName("0.0.0.0"))
    check("direct.host.public", !DirectLink.isBlockedHostName("example.com"))
    for (ip in listOf("127.0.0.1", "10.0.0.1", "172.16.0.1", "192.168.1.1", "169.254.1.1", "100.64.0.1", "::1", "fc00::1", "fe80::1", "::ffff:127.0.0.1")) {
        check("direct.ip.blocked.$ip", DirectLink.isBlockedAddress(InetAddress.getByName(ip)))
    }
    for (ip in listOf("8.8.8.8", "1.1.1.1", "93.184.216.34", "2606:2800:220:1:248:1893:25c8:1946")) {
        check("direct.ip.public.$ip", !DirectLink.isBlockedAddress(InetAddress.getByName(ip)))
    }

    // .part 绑定不含明文 query
    withDir { dir ->
        val part = File(dir, "app.part")
        DownloadFiles.preparePart(part, direct.original, null)
        val metaText = DownloadFiles.metaFile(part).readText()
        check("direct.meta.noquery", !metaText.contains("secret") && metaText.contains("source_direct:"), metaText)
    }

    // ---------- 探测与下载（本地 HTTP 测试服务器） ----------
    withDir { _ ->
        val probeBody = patternBytes(2048)
        val server = TestServer { req, out -> serveFile(req, out, probeBody, etag = "\"p1\"", disposition = "attachment; filename*=UTF-8''%E6%B5%8B%E8%AF%95.bin") }
        try {
            allowLocalTestServer()
            val url = server.url("/download/app.apk?token=secret#frag")
            val probe = DirectDownloader.probe(url, 2000, 2000)
            eq("direct.probe.size", 2048L, probe.size)
            eq("direct.probe.ranges", true, probe.acceptRanges)
            eq("direct.probe.name", "测试.bin", probe.fileName)
            eq("direct.probe.etag", "\"p1\"", probe.etag)
            check("direct.probe.url.query", probe.url.endsWith("?token=secret"), probe.url)
            check("direct.probe.host", probe.host.startsWith("127.0.0.1:"), probe.host)
            check("direct.probe.head", server.records.any { it.startsWith("HEAD /download/app.apk?token=secret") }, server.records.toString())
            clearLocalTestResolver()
            eq("direct.probe.blocked.local", "blocked_host", errorCodeOf { DirectDownloader.probe(url, 1000, 1000) })
            eq("direct.probe.blocked.loopback", "blocked_host", errorCodeOf { DirectDownloader.probe("http://localhost:${server.port}/x", 1000, 1000) })
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // HEAD 405 回退 GET Range: bytes=0-0
    withDir { _ ->
        val body = patternBytes(4096)
        val server = TestServer { req, out ->
            if (req.method == "HEAD") {
                respond(req, out, 405, mapOf("Content-Length" to "0"))
            } else {
                serveFile(req, out, body)
            }
        }
        try {
            allowLocalTestServer()
            val probe = DirectDownloader.probe(server.url("/a.bin"), 2000, 2000)
            eq("direct.probe.fallback.size", 4096L, probe.size)
            eq("direct.probe.fallback.ranges", true, probe.acceptRanges)
            check("direct.probe.fallback.get", server.records.any { it == "GET /a.bin range=bytes=0-0" }, server.records.toString())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // HEAD 报告 0 长度但实际有内容：Range 探测核实真实大小
    withDir { dir ->
        val body = patternBytes(1500)
        val server = TestServer { req, out ->
            if (req.method == "HEAD") {
                respond(req, out, 200, mapOf("Content-Type" to "application/octet-stream", "Content-Length" to "0", "Accept-Ranges" to "bytes"))
            } else {
                serveFile(req, out, body)
            }
        }
        try {
            allowLocalTestServer()
            val probe = DirectDownloader.probe(server.url("/zero-head.bin"), 2000, 2000)
            eq("direct.probe.zero-head.size", 1500L, probe.size)
            eq("direct.probe.zero-head.ranges", true, probe.acceptRanges)
            val outFile = File(dir, "zero-head.part")
            val res = DirectDownloader.download(server.url("/zero-head.bin"), outFile, timeoutMs = 2000, connectTimeoutMs = 1000, connections = 1)
            eq("direct.probe.zero-head.ok", true, res.ok)
            check("direct.probe.zero-head.content", outFile.readBytes().contentEquals(body))
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // HTML 与重定向
    withDir { _ ->
        val server = TestServer { req, out ->
            when {
                req.target.startsWith("/html") -> serveFile(req, out, "<html>hello</html>".toByteArray(), contentType = "text/html; charset=utf-8")
                req.target.startsWith("/redirect-ok") -> respond(req, out, 302, mapOf("Location" to "/file.bin", "Content-Length" to "0"))
                req.target.startsWith("/redirect-file") -> respond(req, out, 302, mapOf("Location" to "file:///etc/passwd", "Content-Length" to "0"))
                req.target.startsWith("/loop") -> respond(req, out, 302, mapOf("Location" to "/loop", "Content-Length" to "0"))
                else -> serveFile(req, out, patternBytes(1024))
            }
        }
        try {
            allowLocalTestServer()
            eq("direct.html.reject", "html_page", errorCodeOf { DirectDownloader.probe(server.url("/html"), 2000, 2000) })
            eq("direct.redirect.ok", 1024L, DirectDownloader.probe(server.url("/redirect-ok"), 2000, 2000).size)
            eq("direct.redirect.file", "bad_redirect", errorCodeOf { DirectDownloader.probe(server.url("/redirect-file"), 2000, 2000) })
            eq("direct.redirect.loop", "too_many_redirects", errorCodeOf { DirectDownloader.probe(server.url("/loop"), 2000, 2000) })
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 重定向到 localhost 被拒绝（URL 里的端口由 TestServer 决定，单独起一个）
    run {
        val server = TestServer { req, out ->
            if (req.target.startsWith("/to-local")) {
                respond(req, out, 302, mapOf("Location" to "http://localhost:${req.headers["host"]?.substringAfter(':') ?: ""}/x", "Content-Length" to "0"))
            } else {
                serveFile(req, out, patternBytes(100))
            }
        }
        try {
            allowLocalTestServer()
            eq("direct.redirect.local", "blocked_host", errorCodeOf { DirectDownloader.probe(server.url("/to-local"), 2000, 2000) })
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 单流下载：支持 Range，从 0 开始完整下完并校验 SHA-256
    withDir { dir ->
        val body = patternBytes(3000)
        val digest = FileHash.sha256(body)
        val server = TestServer { req, out -> serveFile(req, out, body) }
        try {
            allowLocalTestServer()
            val outFile = File(dir, "single.part")
            val res = DirectDownloader.download(
                server.url("/file.bin?token=secret"), outFile, timeoutMs = 2000, connectTimeoutMs = 1000,
                expectedSha256 = digest, connections = 1,
            )
            eq("direct.single.ok", true, res.ok)
            eq("direct.single.bytes", 3000L, res.bytes)
            eq("direct.single.sha", digest, res.sha256)
            eq("direct.single.node", "source_direct", res.nodeId)
            check("direct.single.content", outFile.readBytes().contentEquals(body))
            check("direct.single.getrange", server.records.any { it.startsWith("GET /file.bin?token=secret range=bytes=0-") }, server.records.toString())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 不支持 Range 的服务器：即使 connections=4 也只走单流，暂停不可续传
    withDir { dir ->
        val body = patternBytes(3000)
        val server = TestServer { req, out -> serveFile(req, out, body, acceptRanges = false) }
        try {
            allowLocalTestServer()
            val outFile = File(dir, "norange.part")
            val res = DirectDownloader.download(server.url("/x.bin"), outFile, timeoutMs = 2000, connectTimeoutMs = 1000, connections = 4)
            eq("direct.norange.ok", true, res.ok)
            eq("direct.norange.bytes", 3000L, res.bytes)
            check("direct.norange.content", outFile.readBytes().contentEquals(body))
            check("direct.norange.norangehdr", server.records.none { it.contains("range=bytes") }, server.records.toString())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // Range 续传：已有 .part，从偏移继续
    withDir { dir ->
        val body = patternBytes(3000)
        val digest = FileHash.sha256(body)
        val server = TestServer { req, out -> serveFile(req, out, body) }
        try {
            allowLocalTestServer()
            val url = server.url("/resume.bin?token=secret")
            val outFile = File(dir, "resume.part")
            DownloadFiles.preparePart(outFile, url, digest)
            DownloadFiles.recordResponse(outFile, 3000, "\"v1\"", replace = true)
            outFile.writeBytes(body.copyOfRange(0, 1000))
            val res = DirectDownloader.download(url, outFile, timeoutMs = 2000, connectTimeoutMs = 1000, expectedSha256 = digest, connections = 1)
            eq("direct.resume.ok", true, res.ok)
            eq("direct.resume.bytes", 3000L, res.bytes)
            check("direct.resume.content", outFile.readBytes().contentEquals(body))
            check("direct.resume.range", server.records.any { it.startsWith("GET /resume.bin?token=secret range=bytes=1000-") }, server.records.toString())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // ETag 变化：旧 .part 作废，从 0 重下
    withDir { dir ->
        val body = patternBytes(3000)
        val server = TestServer { req, out -> serveFile(req, out, body, etag = "\"v2\"") }
        try {
            allowLocalTestServer()
            val url = server.url("/etag.bin")
            val outFile = File(dir, "etag.part")
            DownloadFiles.preparePart(outFile, url, null)
            DownloadFiles.recordResponse(outFile, 3000, "\"v1\"", replace = true)
            outFile.writeBytes(body.copyOfRange(0, 1000))
            val res = DirectDownloader.download(url, outFile, timeoutMs = 2000, connectTimeoutMs = 1000, connections = 1)
            eq("direct.etag.ok", true, res.ok)
            check("direct.etag.content", outFile.readBytes().contentEquals(body))
            check("direct.etag.restart0", server.records.any { it.startsWith("GET /etag.bin range=bytes=0-") }, server.records.toString())
            check("direct.etag.noold", server.records.none { it.contains("range=bytes=1000-") }, server.records.toString())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 服务器忽略 Range：回退成强制单流整包重下
    withDir { dir ->
        val body = patternBytes(3000)
        val server = TestServer { req, out ->
            if (req.method == "HEAD") {
                serveFile(req, out, body)
            } else if (req.headers["range"] != null) {
                // 假装支持 HEAD 但 GET 忽略 Range
                respond(
                    req, out, 200,
                    mapOf("Content-Type" to "application/octet-stream", "ETag" to "\"v1\"", "Content-Length" to body.size.toString()),
                    body,
                )
            } else {
                serveFile(req, out, body)
            }
        }
        try {
            allowLocalTestServer()
            val url = server.url("/ignore.bin")
            val outFile = File(dir, "ignore.part")
            DownloadFiles.preparePart(outFile, url, null)
            DownloadFiles.recordResponse(outFile, 3000, "\"v1\"", replace = true)
            outFile.writeBytes(body.copyOfRange(0, 1000))
            val res = DirectDownloader.download(url, outFile, timeoutMs = 2000, connectTimeoutMs = 1000, connections = 1)
            eq("direct.ignore.ok", true, res.ok)
            check("direct.ignore.content", outFile.readBytes().contentEquals(body))
            check("direct.ignore.retry", server.records.any { it == "GET /ignore.bin range=" }, server.records.toString())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 416：把 Range 拒绝当作需要重下
    withDir { dir ->
        val body = patternBytes(3000)
        val first = AtomicBoolean(true)
        val server = TestServer { req, out ->
            if (req.method == "HEAD") {
                serveFile(req, out, body)
            } else if (req.headers["range"] != null && first.compareAndSet(true, false)) {
                respond(req, out, 416, mapOf("Content-Range" to "bytes */3000", "Content-Length" to "0"))
            } else {
                serveFile(req, out, body)
            }
        }
        try {
            allowLocalTestServer()
            val url = server.url("/416.bin")
            val outFile = File(dir, "416.part")
            DownloadFiles.preparePart(outFile, url, null)
            DownloadFiles.recordResponse(outFile, 3000, "\"v1\"", replace = true)
            outFile.writeBytes(body.copyOfRange(0, 1000))
            val res = DirectDownloader.download(url, outFile, timeoutMs = 2000, connectTimeoutMs = 1000, connections = 1)
            eq("direct.416.ok", true, res.ok)
            check("direct.416.content", outFile.readBytes().contentEquals(body))
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 单流 .part 已下满：续传直接校验并收尾，不重下
    withDir { dir ->
        val body = patternBytes(3000)
        val digest = FileHash.sha256(body)
        val server = TestServer { req, out -> serveFile(req, out, body) }
        try {
            allowLocalTestServer()
            val url = server.url("/done.bin")
            val outFile = File(dir, "done.part")
            DownloadFiles.preparePart(outFile, url, digest)
            DownloadFiles.recordResponse(outFile, 3000, "\"v1\"", replace = true)
            outFile.writeBytes(body)
            val res = DirectDownloader.download(url, outFile, timeoutMs = 2000, connectTimeoutMs = 1000, expectedSha256 = digest, connections = 1)
            eq("direct.done.ok", true, res.ok)
            check("direct.done.noget", server.records.none { it.startsWith("GET ") }, server.records.toString())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 摘要不一致、探测缓存大小不一致、下载响应 HTML
    withDir { dir ->
        val body = patternBytes(3000)
        val server = TestServer { req, out ->
            when {
                req.target.startsWith("/html-get") && req.method == "GET" ->
                    serveFile(req, out, "<html>x</html>".toByteArray(), contentType = "text/html")
                else -> serveFile(req, out, body)
            }
        }
        try {
            allowLocalTestServer()
            val shaFile = File(dir, "sha.part")
            val bad = DirectDownloader.download(server.url("/sha.bin"), shaFile, 2000, 1000, expectedSha256 = "0".repeat(64), connections = 1)
            eq("direct.sha.bad", "sha256_mismatch", bad.error)
            check("direct.sha.discard", !shaFile.exists() && !DownloadFiles.metaFile(shaFile).exists())
            val sizeFile = File(dir, "size.part")
            val sizeBad = DirectDownloader.download(server.url("/size.bin"), sizeFile, 2000, 1000, expectedBytes = 2999, connections = 1)
            eq("direct.size.expected", "range_mismatch", sizeBad.error)
            val htmlFile = File(dir, "html.part")
            val htmlBad = DirectDownloader.download(server.url("/html-get"), htmlFile, 2000, 1000, connections = 1)
            eq("direct.html.get", "html_page", htmlBad.error)
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 取消：不可续传清 .part；可续传保留并能继续下完
    withDir { dir ->
        val body = patternBytes(200_000)
        val server = TestServer { req, out -> serveSlow(req, out, body, acceptRanges = false) }
        try {
            allowLocalTestServer()
            val outFile = File(dir, "slow.part")
            val cancel = AtomicBoolean(false)
            val res = DirectDownloader.download(
                server.url("/slow.bin"), outFile, timeoutMs = 3000, connectTimeoutMs = 1000,
                connections = 1, onProgress = { bytes, _ -> if (bytes > 0) cancel.set(true) },
                shouldCancel = { cancel.get() },
            )
            eq("direct.cancel.norange", true, res.cancelled)
            eq("direct.cancel.code", "cancelled", res.error)
            check("direct.cancel.discarded", !outFile.exists())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    withDir { dir ->
        val body = patternBytes(200_000)
        val slowFirst = AtomicBoolean(true)
        val server = TestServer { req, out ->
            if (req.method == "HEAD") serveFile(req, out, body)
            else if (slowFirst.compareAndSet(true, false)) serveSlow(req, out, body, acceptRanges = true)
            else serveFile(req, out, body)
        }
        try {
            allowLocalTestServer()
            val url = server.url("/slow-range.bin")
            val outFile = File(dir, "slow-range.part")
            val cancel = AtomicBoolean(false)
            val firstRes = DirectDownloader.download(
                url, outFile, timeoutMs = 3000, connectTimeoutMs = 1000, connections = 1,
                onProgress = { bytes, _ -> if (bytes > 0) cancel.set(true) },
                shouldCancel = { cancel.get() },
            )
            eq("direct.cancel.range", true, firstRes.cancelled)
            check("direct.cancel.kept", outFile.exists() && outFile.length() >= 64 * 1024, "len=${outFile.length()}")
            val resumed = DirectDownloader.download(url, outFile, timeoutMs = 2000, connectTimeoutMs = 1000, connections = 1)
            eq("direct.cancel.resume.ok", true, resumed.ok)
            check("direct.cancel.resume.content", outFile.readBytes().contentEquals(body))
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 多连接：≥1MB 且支持 Range 时并发分片；完成后内容一致
    withDir { dir ->
        val body = patternBytes(1_200_000)
        val digest = FileHash.sha256(body)
        val server = TestServer { req, out -> serveFile(req, out, body) }
        try {
            allowLocalTestServer()
            val outFile = File(dir, "multi.part")
            val res = DirectDownloader.download(
                server.url("/big.bin"), outFile, timeoutMs = 3000, connectTimeoutMs = 1000,
                expectedSha256 = digest, connections = 4,
            )
            eq("direct.multi.ok", true, res.ok)
            eq("direct.multi.bytes", 1_200_000L, res.bytes)
            eq("direct.multi.sha", digest, res.sha256)
            check("direct.multi.content", outFile.readBytes().contentEquals(body))
            val gets = requestLines(server.records, "GET ")
            check("direct.multi.conns", gets.count { it.contains("range=bytes=") } >= 4, server.records.toString())
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }

    // 多连接取消后保存分片，续传不重下已完成片段
    withDir { dir ->
        val body = patternBytes(1_200_000)
        val digest = FileHash.sha256(body)
        val slowFirst = AtomicBoolean(true)
        val server = TestServer { req, out ->
            if (req.method == "HEAD") serveFile(req, out, body)
            else if (slowFirst.get()) serveSlow(req, out, body, acceptRanges = true)
            else serveFile(req, out, body)
        }
        try {
            allowLocalTestServer()
            val url = server.url("/big-cancel.bin")
            val outFile = File(dir, "big-cancel.part")
            val cancel = AtomicBoolean(false)
            val firstRes = DirectDownloader.download(
                url, outFile, timeoutMs = 3000, connectTimeoutMs = 1000, connections = 4,
                onProgress = { bytes, _ -> if (bytes > 0) cancel.set(true) },
                shouldCancel = { cancel.get() },
            )
            eq("direct.multi.cancel", true, firstRes.cancelled)
            val meta = DownloadFiles.readMeta(outFile)
            check("direct.multi.cancel.meta", meta != null && meta.chunks.isNotEmpty(), meta?.toString().orEmpty())
            slowFirst.set(false)
            val resumed = DirectDownloader.download(url, outFile, timeoutMs = 3000, connectTimeoutMs = 1000, expectedSha256 = digest, connections = 4)
            eq("direct.multi.resume.ok", true, resumed.ok)
            eq("direct.multi.resume.bytes", 1_200_000L, resumed.bytes)
            check("direct.multi.resume.content", outFile.readBytes().contentEquals(body))
        } finally {
            clearLocalTestResolver()
            server.close()
        }
    }
}
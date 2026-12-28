package com.mirrorhub.android.cli

import com.mirrorhub.android.ApkInspector
import com.mirrorhub.android.Bootstrap
import com.mirrorhub.android.BootstrapLoader
import com.mirrorhub.android.CONTRACT_SCHEMA_VERSION
import com.mirrorhub.android.Candidate
import com.mirrorhub.android.DirectDownloader
import com.mirrorhub.android.DirectLink
import com.mirrorhub.android.DownloadFailure
import com.mirrorhub.android.DownloadFiles
import com.mirrorhub.android.DownloadReceipt
import com.mirrorhub.android.Downloader
import com.mirrorhub.android.FileHash
import com.mirrorhub.android.GitHubUrl
import com.mirrorhub.android.LinkBuilder
import com.mirrorhub.android.Prober
import com.mirrorhub.android.Receipts
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

const val VERSION = "0.5.0-pre"

private fun usage() {
    println(
        """
        mirrorhub $VERSION

        用法:
          mirrorhub link <url> [--bootstrap bootstrap.json] [--json]
          mirrorhub probe [--bootstrap bootstrap.json] [--timeout 6000] [--json]
          mirrorhub download <url> -o <file> [--bootstrap bootstrap.json]
                             [--connections 4] [--sha256 <hex>] [--receipt receipt.json] [--json]
          mirrorhub verify <receipt.json> [--file <path>] [--json]
          mirrorhub inspect-apk <file.apk> [--json]

        说明:
          bootstrap.json 默认读当前目录；没有就用 --bootstrap 指定 MirrorHub 的线上地址。
          --json 输出机器可读结果；verify 用凭证里的 SHA-256 重新校验本地文件。
        """.trimIndent()
    )
}

private fun argValue(args: List<String>, name: String): String? {
    val i = args.indexOf(name)
    return if (i >= 0 && i + 1 < args.size) args[i + 1] else null
}

private fun positional(args: List<String>, skipValuesFor: Set<String>): List<String> {
    val out = mutableListOf<String>()
    var i = 0
    while (i < args.size) {
        val a = args[i]
        if (a.startsWith("--")) {
            i += if (a in skipValuesFor) 2 else 1
            continue
        }
        out.add(a)
        i++
    }
    return out
}

private fun JsonObjectBuilder.putNullable(key: String, value: String?) {
    put(key, value?.let(::JsonPrimitive) ?: JsonNull)
}

private fun loadBootstrap(path: String?): Bootstrap? {
    val file = File(path ?: "bootstrap.json")
    if (!file.exists()) return null
    return BootstrapLoader.parse(file.readText())
}

private fun candidatesOf(bootstrap: Bootstrap?): List<Candidate> =
    bootstrap?.let { BootstrapLoader.probeOrder(it.nodes) }
        ?.map { Candidate(it.id, it.url, it.urlTemplate, it.latencyMs, listOf("raw")) }
        ?: emptyList()

private fun cmdLink(args: List<String>) {
    val asJson = "--json" in args
    val url = positional(args, setOf("--bootstrap")).firstOrNull()
    if (url == null) {
        System.err.println("缺少链接")
        exitProcess(2)
    }
    val target = GitHubUrl.parse(url)
    if (target.kind == GitHubUrl.Kind.UNSUPPORTED) {
        System.err.println("暂只支持 HTTP(S) 直链，不支持 ${target.owner} 链接")
        exitProcess(2)
    }
    if (target.kind == GitHubUrl.Kind.DIRECT) {
        val shown = DirectLink.receiptUrl(target.original)
        if (asJson) {
            println(buildJsonObject {
                put("command", "link")
                put("schema_version", CONTRACT_SCHEMA_VERSION)
                put("url", shown)
                put("capability", "direct")
                putJsonArray("links") { }
            }.toString())
        } else {
            println("direct\tdirect\t$shown")
        }
        return
    }
    val bootstrap = loadBootstrap(argValue(args, "--bootstrap"))
    val nodes = candidatesOf(bootstrap)
    if (nodes.isEmpty()) {
        System.err.println("没有可用的 bootstrap 节点，检查 --bootstrap 路径")
        exitProcess(2)
    }
    val capability = LinkBuilder.capabilityFor(target)
    val links = nodes.map { node -> node to LinkBuilder.build(node.url, node.urlTemplate, target) }
    if (asJson) {
        println(buildJsonObject {
            put("command", "link")
            put("schema_version", CONTRACT_SCHEMA_VERSION)
            put("url", url)
            put("capability", capability)
            putJsonArray("links") {
                links.forEach { (node, link) ->
                    add(buildJsonObject {
                        put("id", node.id)
                        put("url", link)
                    })
                }
            }
        }.toString())
    } else {
        for ((node, link) in links) {
            println("${node.id}\t$capability\t$link")
        }
    }
}

private fun cmdProbe(args: List<String>) {
    val asJson = "--json" in args
    val bootstrap = loadBootstrap(argValue(args, "--bootstrap"))
    val nodes = candidatesOf(bootstrap)
    if (nodes.isEmpty()) {
        System.err.println("没有可用的 bootstrap 节点，检查 --bootstrap 路径")
        exitProcess(2)
    }
    val timeout = argValue(args, "--timeout")?.toIntOrNull() ?: 6000
    val results = runBlocking { Prober.probeAll(nodes, timeoutMs = timeout) }
    val sorted = results.sortedBy { it.latencyMs ?: Long.MAX_VALUE }
    val okCount = results.count { it.ok }
    if (asJson) {
        println(buildJsonObject {
            put("command", "probe")
            put("schema_version", CONTRACT_SCHEMA_VERSION)
            put("ok_count", okCount)
            put("total", results.size)
            putJsonArray("nodes") {
                sorted.forEach { r ->
                    add(buildJsonObject {
                        put("id", r.id)
                        put("ok", r.ok)
                        put("latency_ms", r.latencyMs?.let(::JsonPrimitive) ?: JsonNull)
                        putNullable("error", r.error)
                    })
                }
            }
        }.toString())
    } else {
        for (r in sorted) {
            val state = if (r.ok) "ok" else "fail(${r.error})"
            println("${r.latencyMs ?: -1}ms\t$state\t${r.id}")
        }
        println("可用 ${okCount}/${results.size}")
    }
    if (okCount == 0) exitProcess(1)
}

private fun cmdDownload(args: List<String>) {
    val asJson = "--json" in args
    val url = positional(args, setOf("--bootstrap", "-o", "--connections", "--sha256", "--receipt")).firstOrNull()
    val out = argValue(args, "-o") ?: "download.bin"
    if (url == null) {
        System.err.println("缺少链接")
        exitProcess(2)
    }
    val target = GitHubUrl.parse(url)
    if (target.kind == GitHubUrl.Kind.UNSUPPORTED) {
        System.err.println("暂只支持 HTTP(S) 直链，不支持 ${target.owner} 链接")
        exitProcess(2)
    }
    val isDirect = target.kind == GitHubUrl.Kind.DIRECT
    val bootstrap = loadBootstrap(argValue(args, "--bootstrap"))
    val nodes = candidatesOf(bootstrap)
    if (!isDirect && nodes.isEmpty()) {
        System.err.println("没有可用的 bootstrap 节点，检查 --bootstrap 路径")
        exitProcess(2)
    }
    val connections = (argValue(args, "--connections")?.toIntOrNull() ?: 4).coerceIn(1, 8)
    val expected = argValue(args, "--sha256")
    val expectedNorm = expected?.let { FileHash.normalizeSha256(it) }
    if (expected != null && expectedNorm == null) {
        System.err.println("--sha256 需要 64 位十六进制（可带 sha256: 前缀）")
        exitProcess(2)
    }
    val receiptPath = argValue(args, "--receipt")

    val started = System.nanoTime()
    val progress: ((Long, Long?) -> Unit)? = if (asJson) null else { bytes, total ->
        val mb = bytes / 1024.0 / 1024.0
        val tail = total?.let { " / %.1f MB".format(it / 1024.0 / 1024.0) } ?: ""
        print("\r%.1f MB$tail".format(mb))
    }
    val result = if (isDirect) {
        DirectDownloader.download(
            target.original, File(out),
            expectedSha256 = expected,
            connections = connections,
            onProgress = progress,
        )
    } else {
        Downloader.download(
            target, nodes, File(out),
            expectedSha256 = expected,
            connections = connections,
            directUrl = target.original,
            onProgress = progress,
        )
    }
    if (result.ok) DownloadFiles.metaFile(result.file).delete()
    if (!asJson) println()
    val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
    var receiptFile: File? = null
    if (result.ok && receiptPath != null) {
        val digest = result.sha256
        val receipt = DownloadReceipt(
            schemaVersion = CONTRACT_SCHEMA_VERSION,
            title = result.file.name,
            url = if (isDirect) DirectLink.receiptUrl(url) else url,
            localPath = result.file.absolutePath,
            bytes = result.bytes,
            nodeId = result.nodeId,
            time = System.currentTimeMillis(),
            sha256 = digest,
            expectedSha256 = expectedNorm,
            route = result.errors,
            status = if (expectedNorm != null) "verified_digest" else "hash_only",
        )
        val file = File(receiptPath)
        file.parentFile?.mkdirs()
        file.writeText(Receipts.encode(receipt))
        receiptFile = file
    }
    if (asJson) {
        println(buildJsonObject {
            put("command", "download")
            put("schema_version", CONTRACT_SCHEMA_VERSION)
            put("ok", result.ok)
            put("file", result.file.absolutePath)
            put("bytes", result.bytes)
            putNullable("node_id", result.nodeId)
            putNullable("sha256", result.sha256)
            put("nodes_tried", result.nodesTried)
            putJsonArray("route") { result.errors.forEach { add(JsonPrimitive(it)) } }
            putNullable("error", result.error)
            put(
                "message",
                when {
                    result.ok -> "完成"
                    isDirect -> "源站直连失败：" + DownloadFailure.summary(result.errors, result.nodesTried, result.error)
                    else -> DownloadFailure.summary(result.errors, result.nodesTried, result.error)
                },
            )
            put("elapsed_ms", elapsedMs)
            putNullable("receipt", receiptFile?.absolutePath)
        }.toString())
    } else {
        if (!result.ok) {
            val reason = DownloadFailure.summary(result.errors, result.nodesTried, result.error)
            System.err.println(if (isDirect) "下载失败: 源站直连失败：$reason" else "下载失败: ${result.error}")
            exitProcess(1)
        }
        val seconds = elapsedMs / 1000.0
        println("完成: ${result.file.absolutePath} ${result.bytes} 字节，经由 ${result.nodeId}，${"%.1f".format(seconds)} 秒")
        result.sha256?.let { println("SHA-256: $it") }
        receiptFile?.let { println("凭证: ${it.absolutePath}") }
    }
    if (!result.ok) exitProcess(1)
}

private fun cmdVerify(args: List<String>) {
    val asJson = "--json" in args
    val receiptPath = positional(args, setOf("--file")).firstOrNull()
    if (receiptPath == null) {
        System.err.println("缺少凭证文件")
        exitProcess(2)
    }
    val fileArg = argValue(args, "--file")
    val receiptFile = File(receiptPath)
    val receipt = try {
        Receipts.parse(receiptFile.readText())
    } catch (e: Exception) {
        val message = "凭证解析失败: ${e.message.orEmpty()}"
        if (asJson) {
            println(buildJsonObject {
                put("command", "verify")
                put("ok", false)
                put("reason", "bad_receipt")
                put("message", message)
            }.toString())
        } else {
            System.err.println(message)
        }
        exitProcess(2)
    }
    val target = fileArg?.let(::File) ?: File(receipt.localPath)
    val check = Receipts.verify(receipt, target)
    if (asJson) {
        println(buildJsonObject {
            put("command", "verify")
            put("schema_version", receipt.schemaVersion)
            put("ok", check.ok)
            put("reason", check.reason)
            put("message", Receipts.message(check.reason))
            put("file", target.absolutePath)
            putNullable("actual_sha256", check.actualSha256)
            put("actual_bytes", check.actualBytes)
            putNullable("receipt_sha256", receipt.sha256)
        }.toString())
    } else {
        val head = if (check.ok) "通过" else "失败"
        println("$head: ${Receipts.message(check.reason)}")
        println("文件: ${target.absolutePath}")
        check.actualSha256?.let { println("SHA-256: $it") }
    }
    if (!check.ok) exitProcess(1)
}

private fun cmdInspectApk(args: List<String>) {
    val path = positional(args, emptySet()).firstOrNull()
    if (path == null) {
        System.err.println("缺少 APK 文件路径")
        exitProcess(2)
    }
    val result = ApkInspector.inspect(File(path))
    val info = result.info
    if (info == null) {
        System.err.println(result.error ?: "解析 APK 失败")
        exitProcess(1)
    }
    if ("--json" in args) {
        println(buildJsonObject {
            put("command", "inspect-apk")
            put("package_name", info.packageName)
            putNullable("version_name", info.versionName)
            put("version_code", info.versionCode?.let(::JsonPrimitive) ?: JsonNull)
            put("min_sdk", info.minSdk?.let(::JsonPrimitive) ?: JsonNull)
            put("target_sdk", info.targetSdk?.let(::JsonPrimitive) ?: JsonNull)
            putNullable("label", info.label)
            put("size_bytes", info.sizeBytes)
            putJsonArray("permissions") { info.permissions.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("native_abis") { info.nativeAbis.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("signature_schemes") { info.signatureSchemes.forEach { add(JsonPrimitive(it)) } }
            putNullable("signer_sha256", info.signerSha256)
            put("signer_count", info.signerCount)
        }.toString())
    } else {
        println(ApkInspector.summary(info))
    }
}

fun main(args: Array<String>) {
    when (val cmd = args.firstOrNull()) {
        "link" -> cmdLink(args.drop(1))
        "probe" -> cmdProbe(args.drop(1))
        "download" -> cmdDownload(args.drop(1))
        "verify" -> cmdVerify(args.drop(1))
        "inspect-apk" -> cmdInspectApk(args.drop(1))
        "-v", "--version", "version" -> println("mirrorhub $VERSION")
        null, "-h", "--help", "help" -> usage()
        else -> {
            System.err.println("未知命令: $cmd")
            usage()
            exitProcess(2)
        }
    }
}
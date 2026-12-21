package io.github.mihsian77.mirrorhub.cli

import io.github.mihsian77.mirrorhub.Bootstrap
import io.github.mihsian77.mirrorhub.BootstrapLoader
import io.github.mihsian77.mirrorhub.CONTRACT_SCHEMA_VERSION
import io.github.mihsian77.mirrorhub.Candidate
import io.github.mihsian77.mirrorhub.DownloadFailure
import io.github.mihsian77.mirrorhub.DownloadFiles
import io.github.mihsian77.mirrorhub.DownloadReceipt
import io.github.mihsian77.mirrorhub.Downloader
import io.github.mihsian77.mirrorhub.FileHash
import io.github.mihsian77.mirrorhub.GitHubUrl
import io.github.mihsian77.mirrorhub.LinkBuilder
import io.github.mihsian77.mirrorhub.Prober
import io.github.mihsian77.mirrorhub.Receipts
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

const val VERSION = "0.2.0"

private fun usage() {
    println(
        """
        mirrorhub $VERSION

        用法:
          mirrorhub link <github-url> [--bootstrap bootstrap.json] [--json]
          mirrorhub probe [--bootstrap bootstrap.json] [--timeout 6000] [--json]
          mirrorhub download <github-url> -o <file> [--bootstrap bootstrap.json]
                             [--connections 4] [--sha256 <hex>] [--receipt receipt.json] [--json]
          mirrorhub verify <receipt.json> [--file <path>] [--json]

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
        System.err.println("缺少 GitHub 地址")
        exitProcess(2)
    }
    val bootstrap = loadBootstrap(argValue(args, "--bootstrap"))
    val nodes = candidatesOf(bootstrap)
    if (nodes.isEmpty()) {
        System.err.println("没有可用的 bootstrap 节点，检查 --bootstrap 路径")
        exitProcess(2)
    }
    val target = GitHubUrl.parse(url)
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
        System.err.println("缺少 GitHub 地址")
        exitProcess(2)
    }
    val bootstrap = loadBootstrap(argValue(args, "--bootstrap"))
    val nodes = candidatesOf(bootstrap)
    if (nodes.isEmpty()) {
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

    val target = GitHubUrl.parse(url)
    val started = System.nanoTime()
    val result = Downloader.download(
        target, nodes, File(out),
        expectedSha256 = expected,
        connections = connections,
        directUrl = target.original,
        onProgress = if (asJson) null else { bytes, total ->
            val mb = bytes / 1024.0 / 1024.0
            val tail = total?.let { " / %.1f MB".format(it / 1024.0 / 1024.0) } ?: ""
            print("\r%.1f MB$tail".format(mb))
        },
    )
    if (result.ok) DownloadFiles.metaFile(result.file).delete()
    if (!asJson) println()
    val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
    var receiptFile: File? = null
    if (result.ok && receiptPath != null) {
        val digest = result.sha256
        val receipt = DownloadReceipt(
            schemaVersion = CONTRACT_SCHEMA_VERSION,
            title = result.file.name,
            url = url,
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
            put("message", if (result.ok) "完成" else DownloadFailure.summary(result.errors, result.nodesTried, result.error))
            put("elapsed_ms", elapsedMs)
            putNullable("receipt", receiptFile?.absolutePath)
        }.toString())
    } else {
        if (!result.ok) {
            System.err.println("下载失败: ${result.error}")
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

fun main(args: Array<String>) {
    when (val cmd = args.firstOrNull()) {
        "link" -> cmdLink(args.drop(1))
        "probe" -> cmdProbe(args.drop(1))
        "download" -> cmdDownload(args.drop(1))
        "verify" -> cmdVerify(args.drop(1))
        "-v", "--version", "version" -> println("mirrorhub $VERSION")
        null, "-h", "--help", "help" -> usage()
        else -> {
            System.err.println("未知命令: $cmd")
            usage()
            exitProcess(2)
        }
    }
}
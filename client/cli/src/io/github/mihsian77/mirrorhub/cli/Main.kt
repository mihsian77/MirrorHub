package io.github.mihsian77.mirrorhub.cli

import io.github.mihsian77.mirrorhub.Bootstrap
import io.github.mihsian77.mirrorhub.BootstrapLoader
import io.github.mihsian77.mirrorhub.Candidate
import io.github.mihsian77.mirrorhub.Downloader
import io.github.mihsian77.mirrorhub.GitHubUrl
import io.github.mihsian77.mirrorhub.LinkBuilder
import io.github.mihsian77.mirrorhub.Prober
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

const val VERSION = "0.1.0"

private fun usage() {
    println(
        """
        mirrorhub $VERSION

        用法:
          mirrorhub link <github-url> [--bootstrap bootstrap.json]
          mirrorhub probe [--bootstrap bootstrap.json] [--timeout 6000]
          mirrorhub download <github-url> -o <file> [--bootstrap bootstrap.json]

        说明:
          bootstrap.json 默认读当前目录；没有就用 --bootstrap 指定 MirrorHub 的线上地址。
          这个阶段只覆盖命令行核心逻辑，Android 界面在后面接。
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
    for (node in nodes) {
        val link = LinkBuilder.build(node.url, node.urlTemplate, target)
        println("${node.id}\t$capability\t$link")
    }
}

private fun cmdProbe(args: List<String>) {
    val bootstrap = loadBootstrap(argValue(args, "--bootstrap"))
    val nodes = candidatesOf(bootstrap)
    if (nodes.isEmpty()) {
        System.err.println("没有可用的 bootstrap 节点，检查 --bootstrap 路径")
        exitProcess(2)
    }
    val timeout = argValue(args, "--timeout")?.toIntOrNull() ?: 6000
    val results = runBlocking { Prober.probeAll(nodes, timeoutMs = timeout) }
    for (r in results.sortedBy { it.latencyMs ?: Long.MAX_VALUE }) {
        val state = if (r.ok) "ok" else "fail(${r.error})"
        println("${r.latencyMs ?: -1}ms\t$state\t${r.id}")
    }
    val okCount = results.count { it.ok }
    println("可用 ${okCount}/${results.size}")
    if (okCount == 0) exitProcess(1)
}

private fun cmdDownload(args: List<String>) {
    val url = positional(args, setOf("--bootstrap", "-o")).firstOrNull()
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

    val started = System.nanoTime()
    val result = Downloader.download(
        GitHubUrl.parse(url), nodes, File(out),
        onProgress = { bytes, total ->
            val mb = bytes / 1024.0 / 1024.0
            val tail = total?.let { " / %.1f MB".format(it / 1024.0 / 1024.0) } ?: ""
            print("\r%.1f MB$tail".format(mb))
        },
    )
    println()
    if (!result.ok) {
        System.err.println("下载失败: ${result.error}")
        exitProcess(1)
    }
    val seconds = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) / 1000.0
    println("完成: ${result.file.absolutePath} ${result.bytes} 字节，经由 ${result.nodeId}，${"%.1f".format(seconds)} 秒")
}

fun main(args: Array<String>) {
    when (val cmd = args.firstOrNull()) {
        "link" -> cmdLink(args.drop(1))
        "probe" -> cmdProbe(args.drop(1))
        "download" -> cmdDownload(args.drop(1))
        "-v", "--version", "version" -> println("mirrorhub $VERSION")
        null, "-h", "--help", "help" -> usage()
        else -> {
            System.err.println("未知命令: $cmd")
            usage()
            exitProcess(2)
        }
    }
}

package io.github.mihsian77.mirrorhub

import java.io.File

/**
 * 下载落盘的文件名规则。
 *
 * 半成品一律写 `<目标名>.part`，只在下载完整后才改名成正式文件：
 * 同名旧文件（比如各版本都叫 app-debug.apk）不会被 Range 续传当成同一份内容，拼接出坏包。
 */
object DownloadFiles {

    private const val MAX_NAME = 120

    /** 拿掉路径分隔符和控制字符，防止资产名把文件写出下载目录 */
    fun sanitize(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.map { ch -> if (ch.code < 32 || ch == ':' || ch == '*' || ch == '?' || ch == '"' || ch == '<' || ch == '>' || ch == '|') '_' else ch }
            .joinToString("")
            .trim()
            .trimStart('.')
        val name = cleaned.ifBlank { "download" }
        return if (name.length <= MAX_NAME) name else name.take(MAX_NAME)
    }

    /** 正式文件名：目录里已经有同名文件就加 (1)、(2)，不覆盖旧下载 */
    fun targetFile(dir: File, name: String): File {
        val first = File(dir, name)
        if (!first.exists()) return first
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            val candidate = File(dir, "$stem ($i)$ext")
            if (!candidate.exists()) return candidate
            i++
        }
    }

    /** 半成品文件跟目标名绑定，取消后重下同一目标还能续传 */
    fun partFile(target: File): File = File(target.parentFile, "${target.name}.part")

    /** 下完改名；renameTo 在同目录下是原子的，失败才退回复制 */
    fun finish(part: File, target: File): Boolean {
        if (!part.exists()) return false
        if (part.renameTo(target)) return true
        return runCatching {
            part.copyTo(target, overwrite = true)
            part.delete()
            target.exists()
        }.getOrDefault(false)
    }
}

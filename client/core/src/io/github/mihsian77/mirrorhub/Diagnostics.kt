package io.github.mihsian77.mirrorhub

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 脱敏诊断摘要：只在本机拼成文本，供用户复制或对照排查，不写日志也不上传。
 * 任何外部字符串（最近失败、刷新错误）进摘要前都先过 redact()，去掉链接、凭据与本地绝对路径。
 */
object Diagnostics {

    data class Input(
        val appVersion: String = "",
        val versionCode: Long = 0L,
        val androidApi: Int = 0,
        val abis: List<String> = emptyList(),
        val nodesTotal: Int = 0,
        val nodesOnline: Int = 0,
        val nodesFailed: Int = 0,
        val nodesMeasured: Int = 0,
        val snapshotUpdatedAt: Long? = null,
        val refreshRegistered: Boolean? = null,
        val refreshError: String? = null,
        val refreshLastResult: String? = null,
        val refreshNextAt: Long? = null,
        val wifiOnly: Boolean = false,
        val wifiWaiting: Boolean = false,
        val onWifi: Boolean? = null,
        val queueRunning: Int = 0,
        val queueQueued: Int = 0,
        val queuePaused: Int = 0,
        val queueWifiPaused: Int = 0,
        val queueDownloadedBytes: Long = 0L,
        val queueTotalBytes: Long? = null,
        val completedCount: Int = 0,
        val failedCount: Int = 0,
        val recentFailures: List<String> = emptyList(),
        val translationCount: Int = 0,
        val translationBytes: Long = 0L,
        val probeCount: Int = 0,
        val probeBytes: Long = 0L,
        val recentSearchCount: Int = 0,
        val recentSearchBytes: Long = 0L,
        val downloadFileCount: Int = 0,
        val downloadBytes: Long = 0L,
        val orphanPartCount: Int = 0,
        val orphanPartBytes: Long = 0L,
        val tokenSaved: Boolean = false,
        val exportDirSet: Boolean = false,
    )

    private val URL = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    private val SECRET_PARAM = Regex("(?i)\\b(token|access_token|authorization|password|secret)=[^\\s&，,;；]+")
    private val GH_TOKEN = Regex("\\b(?:gh[pousr]_[A-Za-z0-9_]+|github_pat_[A-Za-z0-9_]+)\\b")
    private val WIN_PATH = Regex("(?i)\\b[A-Za-z]:\\\\[^\\s，,;；]+")
    private val UNIX_PATH = Regex("(^|\\s)/(?:data|storage|sdcard|home|Users|tmp|var|etc|proc)/[^\\s，,;；]+")
    private val SPACES = Regex("\\s+")

    /** 去掉链接、凭据赋值、GitHub 令牌形态与本地绝对路径，并压成单行 */
    fun redact(raw: String): String {
        if (raw.isBlank()) return ""
        var s = raw.replace(URL, "[链接已脱敏]")
        s = s.replace(SECRET_PARAM) { "${it.groupValues[1]}=[已脱敏]" }
        s = s.replace(GH_TOKEN, "[凭据已脱敏]")
        s = s.replace(WIN_PATH, "[路径已脱敏]")
        s = s.replace(UNIX_PATH) { it.groupValues[1] + "[路径已脱敏]" }
        s = s.replace(SPACES, " ").trim()
        return if (s.length <= 160) s else s.take(159) + "…"
    }

    fun build(input: Input): String {
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
        fun fmtTime(ms: Long?): String = ms?.let { time.format(Instant.ofEpochMilli(it)) } ?: "未记录"
        fun yesNo(v: Boolean?): String = when (v) {
            true -> "是"
            false -> "否"
            null -> "未知"
        }
        return buildString {
            appendLine("MirrorHub 诊断摘要（本机生成，未上传）")
            val version = input.appVersion.ifBlank { "未知" }
            appendLine(
                "应用：$version（${input.versionCode}）· Android API ${input.androidApi.takeIf { it > 0 } ?: "未知"}" +
                    " · ABI ${input.abis.joinToString("/").ifBlank { "未知" }}"
            )
            appendLine(
                "节点：共 ${input.nodesTotal} · 在线 ${input.nodesOnline} · 异常 ${input.nodesFailed} · 已测 ${input.nodesMeasured}"
            )
            appendLine("快照：${fmtTime(input.snapshotUpdatedAt)}")
            append(
                "后台刷新：" + when (input.refreshRegistered) {
                    true -> "已登记"
                    false -> "未登记"
                    null -> "状态待同步"
                }
            )
            input.refreshNextAt?.takeIf { input.refreshRegistered == true }?.let { append(" · 下次 ${fmtTime(it)}") }
            input.refreshLastResult?.takeIf { it.isNotBlank() }?.let { append(" · 最近 ${redact(it)}") }
            input.refreshError?.takeIf { it.isNotBlank() && input.refreshRegistered == false }?.let { append("（${redact(it)}）") }
            appendLine()
            appendLine("网络：仅 Wi-Fi ${if (input.wifiOnly) "开" else "关"} · 当前 Wi-Fi ${yesNo(input.onWifi)} · 等待 Wi-Fi ${yesNo(input.wifiWaiting)}")
            append(
                "队列：进行中 ${input.queueRunning} · 等待 ${input.queueQueued} · 暂停 ${input.queuePaused}" +
                    "（等待 Wi-Fi ${input.queueWifiPaused}）· 已下 ${formatBytes(input.queueDownloadedBytes)}"
            )
            input.queueTotalBytes?.let { append(" / 总 ${formatBytes(it)}") }
            appendLine()
            appendLine("记录：完成 ${input.completedCount} · 失败 ${input.failedCount}")
            if (input.recentFailures.isEmpty()) {
                appendLine("最近失败：无")
            } else {
                appendLine("最近失败：")
                input.recentFailures.take(3).forEach { appendLine("- ${redact(it)}") }
            }
            appendLine(
                "缓存：翻译 ${input.translationCount} 条 (${formatBytes(input.translationBytes)})" +
                    " · 测速 ${input.probeCount} 条 (${formatBytes(input.probeBytes)})" +
                    " · 最近搜索 ${input.recentSearchCount} 条 (${formatBytes(input.recentSearchBytes)})"
            )
            appendLine(
                "下载目录：完成文件 ${input.downloadFileCount} 个 (${formatBytes(input.downloadBytes)})" +
                    " · 孤立片段 ${input.orphanPartCount} 个 (${formatBytes(input.orphanPartBytes)})"
            )
            appendLine("设置：Token ${if (input.tokenSaved) "已保存" else "未设置"} · 自定义导出目录 ${if (input.exportDirSet) "已设置" else "未设置"}")
        }.trimEnd()
    }

    /** 进度和文件大小显示：1024 进制，MB 保留一位小数、KB 取整；通知栏和界面共用 */
    fun formatProgressBytes(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024.0
        var i = 0
        while (value >= 1024.0 && i < units.lastIndex) {
            value /= 1024.0
            i++
        }
        return String.format(Locale.US, if (value >= 100) "%.0f %s" else "%.1f %s", value, units[i])
    }
}